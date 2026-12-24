package launcher.backend

import java.io.InputStream
import kotlinx.coroutines.runBlocking
import launcher.contracts.Chat
import launcher.contracts.Line
import launcher.contracts.Message
import launcher.contracts.Model
import launcher.contracts.Passage
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Role
import launcher.contracts.Sound
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import launcher.contracts.Use
import launcher.contracts.WebRequest
import launcher.contracts.Wire
import org.json.JSONObject
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

/** A server with fixed answers, by "METHOD path". */
private class FakeWire(private val answers: Map<String, ByteArray>) : Wire {
    val sent = mutableListOf<Pair<String, String>>()

    override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T {
        val key = "${request.method} ${request.path}"
        sent += key to request.body?.toString(Charsets.ISO_8859_1).orEmpty()
        return read((answers[key] ?: throw Refused(404, "")).inputStream())
    }
}

private fun wire(vararg answers: Pair<String, String>) = FakeWire(answers.associate { (key, text) -> key to text.toByteArray() })

class BackendTest {
    private val models = { Models("llama", "whisper", "piper", "amy") }

    private fun stream(vararg deltas: String, finish: String = "stop") =
        deltas.joinToString("") { "data: {\"choices\":[{\"delta\":$it}]}\n\n" } + "data: {\"choices\":[{\"delta\":{},\"finish_reason\":\"$finish\"}]}\n\ndata: [DONE]\n\n"

    @Test fun `puts a streamed answer together`() = runBlocking {
        val heard = mutableListOf<String>()
        val wire = wire("POST /v1/chat/completions" to stream("""{"content":"Hel"}""", """{"content":"lo"}"""))
        assertEquals(Message(Role.ASSISTANT, "Hello"), ServerMind(wire, models).answer(listOf(Message(Role.USER, "Hi")), emptyList(), heard::add))
        assertEquals(listOf("Hel", "Hello"), heard)
        assertEquals("llama", JSONObject(wire.sent.single().second).getString("model"))
    }

    @Test fun `puts a tool call together from its pieces`() = runBlocking {
        val wire = wire("POST /v1/chat/completions" to stream(
            """{"tool_calls":[{"index":0,"id":"a","function":{"name":"timer","arguments":"{\"sec"}}]}""",
            """{"tool_calls":[{"index":0,"function":{"arguments":"onds\":540}"}}]}""", finish = "tool_calls",
        ))
        val tool = Tool("timer", "Sets a timer", mapOf("seconds" to "How long", "label" to "Its name"), setOf("label"))
        assertEquals(listOf(ToolCall("a", "timer", mapOf("seconds" to "540"))), ServerMind(wire, models).answer(emptyList(), listOf(tool)).calls)
        val function = JSONObject(wire.sent.single().second).getJSONArray("tools").getJSONObject(0).getJSONObject("function")
        assertEquals("[\"seconds\"]", function.getJSONObject("parameters").getJSONArray("required").toString())
    }

    @Test fun `a broken tool call keeps its name and loses its values`() = runBlocking {
        val wire = wire("POST /v1/chat/completions" to stream("""{"tool_calls":[{"index":0,"function":{"name":"timer","arguments":"{oops"}}]}"""))
        assertEquals(ToolCall("call_0", "timer", emptyMap()), ServerMind(wire, models).answer(emptyList(), emptyList()).calls.single())
    }

    @Test fun `an answer that stops halfway is a dropped connection`() {
        val wire = wire("POST /v1/chat/completions" to "data: {\"choices\":[{\"delta\":{\"content\":\"Hal\"}}]}\n\n")
        assertTrue(assertThrows(Problem::class.java) { runBlocking { ServerMind(wire, models).answer(emptyList(), emptyList()) } }.unreachable)
    }

    @Test fun `leaves out what a model thinks`() {
        assertEquals("Yes.", withoutThoughts("<think>hm</think>\n\nYes."))
        assertEquals("", withoutThoughts("<think>still thinking"))
    }

    @Test fun `sends speech as a WAV file and reads the language`() = runBlocking {
        val wire = wire("POST /v1/audio/transcriptions" to """{"text":" Hola. ","language":"es"}""")
        val heard = ServerMind(wire, models).hear(Sound(floatArrayOf(0f, 1f), 16_000))
        assertEquals("Hola. es", "${heard.text} ${heard.language}")
        assertTrue("name=\"model\"\r\n\r\nwhisper\r\n" in wire.sent.single().second)
    }

    @Test fun `reads the voice it gets`() = runBlocking {
        val wire = FakeWire(mapOf("POST /v1/audio/speech" to encodeWav(Sound(floatArrayOf(0f, 0.5f, -0.5f), 22_050))))
        val sound = ServerMind(wire, models).speak("Hi")
        assertEquals(22_050, sound.rate)
        assertArrayEquals(floatArrayOf(0f, 0.5f, -0.5f), sound.samples, 0.001f)
        assertEquals("amy", JSONObject(wire.sent.single().second).getString("voice"))
    }

    @Test fun `sound that isn't WAV is a problem in words`() {
        assertThrows(Problem::class.java) { decodeWav("ID3 something else".toByteArray()) }
    }

    @Test fun `a model that was not chosen says where to choose it`() {
        val problem = assertThrows(Problem::class.java) { runBlocking { ServerMind(wire()) { Models("", "", "") }.speak("Hi") } }
        assertTrue("voice model" in problem.message)
    }

    @Test fun `lists models with their uses`() = runBlocking {
        val wire = wire("GET /api/models/capabilities" to """{"data":[{"id":"a","capabilities":["FLAG_CHAT","FLAG_VISION"]},{"id":"b","capabilities":["FLAG_TTS"],"disabled":true}]}""")
        assertEquals(listOf(Model("a", setOf(Use.CHAT))), Library(wire).models())
    }

    @Test fun `finds the Launcher project again after it was renamed`() = runBlocking {
        val wire = wire("GET /api/chats/projects" to """{"projects":[{"id":"p1","name":"My phone"},{"id":"p2","name":"Launcher"}]}""")
        assertEquals("p1", Library(wire).project("p1"))
        assertEquals("p2", Library(wire).project(""))
    }

    @Test fun `makes the Launcher project when there is none`() = runBlocking {
        val wire = wire("GET /api/chats/projects" to """{"projects":[]}""", "POST /api/chats/projects" to """{"id":"new"}""")
        assertEquals("new", Library(wire).project("gone"))
    }

    @Test fun `copies a chat and puts it in the project`() = runBlocking {
        val wire = wire("POST /api/chats/import" to """{"id":"c9"}""", "PUT /api/chats/c9/project" to "{}")
        val library = Library(wire)
        library.moveChat(library.importChat(Chat("x", listOf(Line(true, "When is it?", 0), Line(false, "Now.", 1000))), "llama"), "p1")
        val file = JSONObject(wire.sent[0].second).getJSONObject("chat")
        assertEquals("When is it?", file.getString("title"))
        assertEquals("""{"at":"1970-01-01T00:00:01Z","role":"assistant","text":"Now."}""", file.getJSONArray("messages").getJSONObject(1).let { JSONObject(it.toString()).toSortedText() })
        assertEquals("""{"project_id":"p1"}""", wire.sent[1].second)
    }

    private fun JSONObject.toSortedText() = keys().asSequence().sorted().joinToString(",", "{", "}") { "\"$it\":\"${getString(it)}\"" }

    @Test fun `searches every collection`() = runBlocking {
        val wire = wire("GET /api/collections" to """{"collections":["House papers"]}""",
            "POST /api/collections/House%20papers/search" to """{"results":[{"content":"By 14 February","metadata":{"filename":"Boiler.pdf"}}]}""")
        assertEquals(listOf(Passage("By 14 February", "Boiler.pdf")), Library(wire).search("boiler"))
    }

    @Test fun `says what the server's refusals mean`() {
        assertTrue("API key" in inWords(Refused(401, "")))
        assertTrue("out of memory" in inWords(Refused(500, """{"error":{"message":"out of memory"}}""")))
    }
}

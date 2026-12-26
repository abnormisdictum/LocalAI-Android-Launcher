package launcher.backend

import java.io.InputStream
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import launcher.contracts.Agent
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.WebRequest
import launcher.contracts.Wire
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class AgentsTest {
    private val asked = CompletableDeferred<Unit>()
    private val sent = mutableListOf<Pair<String, String>>()
    private val answers = mutableMapOf(
        "GET /api/chats/agents" to """{"agents":[{"id":"a1","name":"Helper"},{"id":"a2","name":"Asleep","paused":true},{"id":"a3","name":"Work","project_id":"p7"}]}""",
        "POST /api/chats" to """{"id":"c1"}""",
        "GET /api/chats/c1/messages?after=0&limit=1000" to """{"messages":[{"seq":2,"role":"assistant","text":"Older"}]}""",
        "GET /api/chats/c1/messages?after=2&limit=1000" to """{"messages":[{"seq":3,"role":"user","text":"Rain?"},{"seq":4,"role":"tool","text":"found"},{"seq":5,"role":"assistant","text":"Yes, at noon."}]}""",
        "POST /api/chats/c1/messages" to """{"started":true}""",
        "GET /api/chats/c1" to """{"id":"c1","running":false}""",
        "POST /api/chats/c1/stop" to "{}",
    )
    private val agents = Agents(object : Wire {
        override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T {
            val key = "${request.method} ${request.path}"
            sent += key to request.body?.decodeToString().orEmpty()
            if (key == "POST /api/chats/c1/messages") asked.complete(Unit)
            return read((answers[key] ?: throw Problem("Not there", cause = Refused(404, ""))).byteInputStream())
        }
    })

    private fun stopped() = sent.any { it.first == "POST /api/chats/c1/stop" }

    @Test fun `lists the agents that aren't paused`() = runBlocking {
        assertEquals(listOf(Agent("a1", "Helper"), Agent("a3", "Work", "p7")), agents.all())
        answers.clear()
        assertEquals(emptyList<Agent>(), agents.all())
    }

    @Test fun `a chat begins in the launcher's project, or in the agent's own`() = runBlocking {
        agents.begin(Agent("a1", "Helper"), "llama", "p1")
        assertTrue(""""project_id":"p1"""" in sent.last().second)
        agents.begin(Agent("a3", "Work", "p7"), "llama", "p1")
        assertTrue(""""project_id":"p7"""" in sent.last().second)
    }

    @Test fun `gives the answer to this question`() = runBlocking {
        assertEquals("Yes, at noon.", agents.ask("c1", "Rain?") {})
        assertFalse(stopped())
    }

    @Test fun `hears the answer while it is written, anew after each tool`() = runBlocking {
        answers["GET /api/chats/c1/events"] = listOf(""""kind":"text","text":"Let me """", """"kind":"text","text":"look."""", """"kind":"tool_start","tool":{"name":"web"}""", """"kind":"reasoning","text":"Hm"""", """"kind":"text","text":"Yes, at noon."""", """"kind":"turn_end"""")
            .joinToString("") { "event: x\ndata: {$it}\n\n" }
        val heard = mutableListOf<String>()
        assertEquals("Yes, at noon.", agents.ask("c1", "Rain?") { synchronized(heard) { heard += it } })
        assertEquals(listOf("Let me ", "Let me look.", "", "Yes, at noon."), heard)
    }

    @Test fun `tells why the agent failed`() {
        answers["GET /api/chats/c1/messages?after=2&limit=1000"] = """{"messages":[{"seq":3,"role":"failure","text":"No model"}]}"""
        assertTrue("No model" in assertThrows(Problem::class.java) { runBlocking { agents.ask("c1", "Rain?") {} } }.message)
    }

    @Test fun `stops an agent that waits for a yes`() {
        answers["GET /api/chats/c1"] = """{"running":true,"host_consent":{"command":"rm"}}"""
        assertThrows(Problem::class.java) { runBlocking { agents.ask("c1", "Rain?") {} } }
        assertTrue(stopped())
    }

    @Test fun `stops the agent when the person stops`() = runBlocking {
        answers["GET /api/chats/c1"] = """{"running":true}"""
        val asking = launch { agents.ask("c1", "Rain?") {} }
        asked.await()
        asking.cancelAndJoin()
        assertTrue(stopped())
    }

    @Test fun `knows a chat that is gone`() = runBlocking {
        assertTrue(agents.has("c1"))
        assertFalse(agents.has("c2"))
    }
}

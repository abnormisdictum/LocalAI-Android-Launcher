package launcher.app

import com.sun.net.httpserver.HttpServer
import java.net.InetSocketAddress
import java.util.concurrent.ConcurrentHashMap
import java.util.concurrent.CopyOnWriteArrayList
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger
import org.json.JSONArray
import org.json.JSONObject

/** A LocalAI server on this computer with fixed answers, which remembers what it was asked. */
class FakeLocalAI : AutoCloseable {
    val asked = CopyOnWriteArrayList<Pair<String, String>>()
    val answers = ConcurrentHashMap(
        mapOf(
            "GET /api/models/capabilities" to """{"data":[{"id":"llama","capabilities":["FLAG_CHAT"]},{"id":"whisper","capabilities":["FLAG_TRANSCRIPT"]}]}""",
            "GET /api/chats/projects" to """{"projects":[{"id":"p1","name":"Launcher"}]}""",
            "GET /api/chats/projects/p1/memory" to """{"index":"- Likes tea"}""",
        ),
    )

    /** What the model says, one reply for each time it is asked. */
    val replies = CopyOnWriteArrayList<String>()

    /** What the agent of the chat "helped" answers, one each time it is told something. */
    val agentReplies = CopyOnWriteArrayList<String>()
    private val told = CopyOnWriteArrayList<String>()

    private fun agent(key: String): String? = when {
        key == "GET /api/chats/agents" -> """{"agents":[{"id":"a1","name":"Home helper"}]}"""
        key == "POST /api/chats" -> """{"id":"helped"}"""
        key == "GET /api/chats/helped" -> """{"running":false}"""
        key == "POST /api/chats/helped/messages" -> { told += listOf("user", agentReplies.removeAt(0)); """{"started":true}""" }
        key.startsWith("GET /api/chats/helped/messages?after=") -> lines(key.substringAfter("after=").substringBefore('&').toInt())
        else -> null
    }

    private fun lines(after: Int) = JSONObject().put("messages", JSONArray(told.withIndex().drop(after).map { (index, text) -> JSONObject().put("seq", index + 1).put("role", if (index % 2 == 0) "user" else "assistant").put("text", text) })).toString()

    /** What the agent was told, in order. */
    fun agentWasTold() = asked.filter { it.first == "POST /api/chats/helped/messages" }.map { JSONObject(it.second).getString("text") }

    /** The chats that someone went on with on the server. */
    val touched = CopyOnWriteArrayList<String>()

    private val made = AtomicInteger()

    /** What the server does with the chats copied to it, which are called c1, c2 and so on; null for any other request. */
    private fun chats(key: String): String? = when {
        key == "POST /api/chats/import" -> """{"id":"c${made.incrementAndGet()}"}"""
        Regex("GET /api/chats/c\\d+").matches(key) -> """{"created":"1","updated":"${if (key.substringAfterLast('/') in touched) 2 else 1}"}"""
        Regex("(PUT|DELETE) /api/chats/c\\d+(/project)?").matches(key) -> "{}"
        else -> null
    }

    private val server = HttpServer.create(InetSocketAddress("127.0.0.1", 0), 0).apply {
        executor = Executors.newCachedThreadPool()
        createContext("/") { call ->
            val key = "${call.requestMethod} ${call.requestURI}"
            asked += key to call.requestBody.readBytes().decodeToString()
            val answer = if (key == "POST /v1/chat/completions") replies.removeAt(0) else answers[key] ?: agent(key) ?: chats(key)
            val bytes = answer.orEmpty().toByteArray()
            call.sendResponseHeaders(if (answer == null) 404 else 200, bytes.size.toLong().takeIf { it > 0 } ?: -1)
            call.responseBody.use { it.write(bytes) }
        }
        start()
    }
    val address = "http://127.0.0.1:${server.address.port}"

    fun says(words: String) = replies.add(stream(JSONObject().put("content", words)))

    fun wants(tool: String, vararg values: Pair<String, String>) = replies.add(
        stream(JSONObject().put("tool_calls", JSONArray().put(JSONObject().put("index", 0).put("id", "t").put("function", JSONObject().put("name", tool).put("arguments", JSONObject(mapOf(*values)).toString()))))),
    )

    private fun stream(delta: JSONObject) = "data: {\"choices\":[{\"delta\":$delta}]}\n\ndata: {\"choices\":[{\"delta\":{},\"finish_reason\":\"stop\"}]}\n\ndata: [DONE]\n\n"

    /** The messages of the last time the model was asked. */
    fun lastMessages(): JSONArray = JSONObject(asked.last { it.first == "POST /v1/chat/completions" }.second).getJSONArray("messages")

    override fun close() = server.stop(0)
}

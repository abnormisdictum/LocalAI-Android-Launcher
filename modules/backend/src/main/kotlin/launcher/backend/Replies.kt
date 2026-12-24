package launcher.backend

import java.io.InputStream
import launcher.contracts.Message
import launcher.contracts.Problem
import launcher.contracts.Role
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** What /v1/chat/completions is asked. */
internal fun chatRequest(model: String, messages: List<Message>, tools: List<Tool>): JSONObject {
    val request = JSONObject().put("model", model).put("stream", true).put("messages", JSONArray(messages.map(::messageJson)))
    if (tools.isNotEmpty()) request.put("tools", JSONArray(tools.map(::toolJson)))
    return request
}

private fun messageJson(message: Message): JSONObject {
    val json = JSONObject().put("role", message.role.name.lowercase()).put("content", message.text)
    if (message.answers.isNotEmpty()) json.put("tool_call_id", message.answers)
    if (message.calls.isNotEmpty()) json.put("tool_calls", JSONArray(message.calls.map(::callJson)))
    return json
}

private fun callJson(call: ToolCall) = JSONObject().put("id", call.id).put("type", "function")
    .put("function", JSONObject().put("name", call.tool).put("arguments", JSONObject(call.values).toString()))

private fun toolJson(tool: Tool): JSONObject {
    val inputs = JSONObject()
    tool.inputs.forEach { (name, about) -> inputs.put(name, JSONObject().put("type", "string").put("description", about)) }
    val parameters = JSONObject().put("type", "object").put("properties", inputs).put("required", JSONArray(tool.inputs.keys - tool.optional))
    return JSONObject().put("type", "function").put("function", JSONObject().put("name", tool.name).put("description", tool.about).put("parameters", parameters))
}

/** Reads a streamed reply to its end; [onWords] hears the text so far each time there is more. */
internal fun readReply(answer: InputStream, onWords: (String) -> Unit): Message {
    val words = StringBuilder()
    val calls = sortedMapOf<Int, PartialCall>()
    var finished = false
    for (event in events(answer)) {
        if (event.has("error")) throw Problem("Your server ran into a problem while answering.")
        val choice = event.optJSONArray("choices").objects().firstOrNull() ?: continue
        finished = finished || choice.text("finish_reason").isNotEmpty()
        val piece = choice.optJSONObject("delta") ?: continue
        piece.optJSONArray("tool_calls").objects().forEach { calls.getOrPut(it.optInt("index")) { PartialCall() }.add(it) }
        if (piece.text("content").isNotEmpty()) onWords(withoutThoughts(words.append(piece.text("content")).toString()))
    }
    if (!finished) throw Problem("The connection to your server dropped.", unreachable = true)
    return Message(Role.ASSISTANT, withoutThoughts(words.toString()), calls.map { (index, call) -> call.whole(index) })
}

/** The JSON of each "data:" line, up to the one that says the stream is done. */
private fun events(answer: InputStream): Sequence<JSONObject> = answer.bufferedReader().lineSequence()
    .filter { it.startsWith("data:") }.map { it.removePrefix("data:").trim() }
    .takeWhile { it != "[DONE]" }.filter(String::isNotEmpty).map(::JSONObject)

/** Some models write what they think between these marks; that is not part of the answer. */
internal fun withoutThoughts(text: String) = text.replace(Regex("(?s)<think>.*?(</think>|\\z)"), "").trimStart()

/** A tool call that arrives bit by bit: its id and name once, its arguments in pieces. */
private class PartialCall {
    private var id = ""
    private var name = ""
    private val arguments = StringBuilder()

    fun add(piece: JSONObject) {
        val function = piece.optJSONObject("function") ?: JSONObject()
        id = id.ifEmpty { piece.text("id") }
        name = name.ifEmpty { function.text("name") }
        arguments.append(function.text("arguments"))
    }

    fun whole(index: Int) = ToolCall(id.ifEmpty { "call_$index" }, name, values(arguments.toString()))
}

/** The arguments a model wrote; none when it wrote something that isn't JSON, which the tool then complains about. */
private fun values(arguments: String): Map<String, String> = try {
    val json = JSONObject(arguments.ifBlank { "{}" })
    json.keys().asSequence().filterNot(json::isNull).associateWith { json.get(it).toString() }
} catch (_: JSONException) {
    emptyMap()
}

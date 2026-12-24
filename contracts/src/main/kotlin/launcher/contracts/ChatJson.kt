package launcher.contracts

import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Messages and tools as JSON, the way OpenAI's chat completions have them. The server and the phone's engine both read it. */

fun json(message: Message): JSONObject {
    val json = JSONObject().put("role", message.role.name.lowercase()).put("content", message.text)
    if (message.answers.isNotEmpty()) json.put("tool_call_id", message.answers)
    if (message.calls.isNotEmpty()) json.put("tool_calls", JSONArray(message.calls.map(::json)))
    return json
}

private fun json(call: ToolCall) = JSONObject().put("id", call.id).put("type", "function")
    .put("function", JSONObject().put("name", call.tool).put("arguments", JSONObject(call.values).toString()))

fun json(tool: Tool): JSONObject {
    val inputs = JSONObject()
    tool.inputs.forEach { (name, about) -> inputs.put(name, JSONObject().put("type", "string").put("description", about)) }
    val parameters = JSONObject().put("type", "object").put("properties", inputs).put("required", JSONArray(tool.inputs.keys - tool.optional))
    return JSONObject().put("type", "function").put("function", JSONObject().put("name", tool.name).put("description", tool.about).put("parameters", parameters))
}

/** The arguments a model wrote; none when it wrote something that isn't JSON, which the tool then complains about. */
fun readValues(arguments: String): Map<String, String> = try {
    val json = JSONObject(arguments.ifBlank { "{}" })
    json.keys().asSequence().filterNot(json::isNull).associateWith { json.get(it).toString() }
} catch (_: JSONException) {
    emptyMap()
}

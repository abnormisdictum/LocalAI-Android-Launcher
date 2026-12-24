package launcher.backend

import java.io.InputStream
import java.net.URLEncoder
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.WebRequest
import launcher.contracts.Wire
import org.json.JSONArray
import org.json.JSONException
import org.json.JSONObject

/** Asks for the JSON at [path], sending [body] when there is one. */
internal suspend fun Wire.json(method: String, path: String, body: JSONObject? = null): JSONObject =
    ask(WebRequest(method, path, body?.toString()?.toByteArray())) { answer -> answer.bufferedReader().readText().let { if (it.isBlank()) JSONObject() else JSONObject(it) } }

/** Sends [request]; what the server refuses, or answers in a way the app can't read, becomes a [Problem] in words. */
internal suspend fun <T> Wire.ask(request: WebRequest, read: (InputStream) -> T): T = try {
    send(request, read)
} catch (refused: Refused) {
    throw Problem(inWords(refused), cause = refused)
} catch (odd: JSONException) {
    throw Problem("The server's answer couldn't be read. Is this a LocalAI server?", cause = odd)
}

internal fun inWords(refused: Refused): String = when (refused.code) {
    401, 403 -> "The server didn't accept this app. Check the API key in Settings."
    404 -> "Your server doesn't offer that. It may need a newer version of LocalAI."
    in 300..399 -> "The server sent the app to another address, which it never follows. Enter the final address in Settings."
    in 500..599 -> "Your server ran into a problem." + said(refused.body)
    else -> "Your server couldn't do that." + said(refused.body)
}

/** The server's own words in an error's [body]: {"error": {"message"}} or {"error": "message"}. */
private fun said(body: String): String {
    val json = runCatching { JSONObject(body) }.getOrNull() ?: return ""
    val message = json.optJSONObject("error")?.optString("message") ?: json.optString("error")
    return if (message.isBlank()) "" else " It says: " + message.take(200)
}

/** [text] made safe for one part of a path. */
internal fun encoded(text: String): String = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

internal fun JSONArray?.objects(): List<JSONObject> = if (this == null) emptyList() else (0 until length()).mapNotNull(::optJSONObject)

internal fun JSONArray?.texts(): List<String> = if (this == null) emptyList() else (0 until length()).map(::getString)

/** The text under [key]; "" when it is missing or null. */
internal fun JSONObject.text(key: String): String = if (isNull(key)) "" else optString(key)

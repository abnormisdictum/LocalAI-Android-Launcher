package launcher.chats

import java.io.File
import java.util.UUID
import launcher.contracts.Chat
import launcher.contracts.Line
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the conversations in [folder] on the phone, one file each, and knows which still need copying to the server. */
class Chats(private val folder: File) {

    /** The conversation going on at [now]; a new one after ten quiet minutes. */
    fun current(now: Long): Chat = all().firstOrNull()?.takeIf { it.remoteId.isEmpty() && now - it.changed < QUIET_MS } ?: new()

    fun new() = Chat(UUID.randomUUID().toString())

    fun add(chat: Chat, line: Line): Chat = chat.copy(lines = chat.lines + line).also(::save)

    /** The conversations that are over at [now] and not yet in the Launcher project. */
    fun toCopy(now: Long): List<Chat> = all().filter { !it.copied && now - it.changed >= QUIET_MS }

    fun save(chat: Chat) {
        folder.mkdirs()
        val part = File(folder, "${chat.id}.part")
        part.writeText(json(chat).toString())
        check(part.renameTo(File(folder, "${chat.id}.json"))) { "Could not keep chat ${chat.id}" }
        forgetOld()
    }

    /** Every conversation on the phone, the latest first. */
    private fun all(): List<Chat> = files().mapNotNull(::read).sortedByDescending(Chat::changed)

    private fun files() = folder.listFiles { file -> file.extension == "json" }.orEmpty().toList()

    /** A file that can't be read is left alone: one bad chat must not stop the others. */
    private fun read(file: File): Chat? = runCatching { chat(JSONObject(file.readText())) }.getOrNull()

    /** The server has the copies, so only the latest stay here. */
    private fun forgetOld() = all().filter(Chat::copied).drop(KEPT).forEach { File(folder, "${it.id}.json").delete() }

    private fun json(chat: Chat) = JSONObject().put("id", chat.id).put("remote", chat.remoteId).put("copied", chat.copied)
        .put("lines", JSONArray(chat.lines.map { JSONObject().put("mine", it.mine).put("text", it.text).put("at", it.at) }))

    private fun chat(json: JSONObject) = Chat(json.getString("id"), lines(json.getJSONArray("lines")), json.getString("remote"), json.getBoolean("copied"))

    private fun lines(json: JSONArray) = (0 until json.length()).map(json::getJSONObject).map { Line(it.getBoolean("mine"), it.getString("text"), it.getLong("at")) }

    companion object {
        const val QUIET_MS = 10 * 60_000L
        private const val KEPT = 20
    }
}

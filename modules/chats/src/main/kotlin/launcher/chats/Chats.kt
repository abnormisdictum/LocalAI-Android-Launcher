package launcher.chats

import java.io.File
import java.util.UUID
import launcher.contracts.Chat
import launcher.contracts.Line
import launcher.contracts.ServerChat
import org.json.JSONArray
import org.json.JSONObject

/** Keeps the conversations in [folder] on the phone, one file each, and knows which still need copying to which chat on the server. */
class Chats(private val folder: File) {

    /** The conversation going on at [now]; a new one after ten quiet minutes. */
    fun current(now: Long): Chat = all().firstOrNull()?.takeIf { !it.copied && now - it.changed < QUIET_MS } ?: new()

    fun new() = Chat(UUID.randomUUID().toString())

    fun add(chat: Chat, line: Line): Chat = chat.copy(lines = chat.lines + line).also(::save)

    /** The conversations that are over at [now] and not yet on the server, the oldest first. */
    fun toCopy(now: Long): List<Chat> = all().filter { !it.copied && now - it.changed >= QUIET_MS }.reversed()

    /** The latest chat on the server; null when there is none to add to. */
    fun onServer(): ServerChat? = runCatching { serverChat(JSONObject(serverFile.readText())) }.getOrNull()

    fun keep(chat: ServerChat) = write(serverFile, json(chat))

    /** Forgets the chat on the server, so that the next conversation begins another there. */
    fun forgetServer() { serverFile.delete() }

    /** Whether [lines] still belong in [chat], which holds what was said within [minutes] of its first words. */
    fun belong(lines: List<Line>, chat: ServerChat, minutes: Int): Boolean =
        lines.first().at - chat.lines.first().at < minutes * 60_000L && chat.lines.size + lines.size <= MOST_LINES

    fun save(chat: Chat) {
        write(File(folder, "${chat.id}.json"), json(chat))
        forgetOld()
    }

    private val serverFile = File(folder, "server.chat")

    /** Replaces [file] in one go, so that it is never half written. */
    private fun write(file: File, content: JSONObject) {
        folder.mkdirs()
        val part = File(folder, "${file.name}.part")
        part.writeText(content.toString())
        check(part.renameTo(file)) { "Could not keep ${file.name}" }
    }

    /** Every conversation on the phone, the latest first. */
    private fun all(): List<Chat> = files().mapNotNull(::read).sortedByDescending(Chat::changed)

    private fun files() = folder.listFiles { file -> file.extension == "json" }.orEmpty().toList()

    /** A file that can't be read is left alone: one bad chat must not stop the others. */
    private fun read(file: File): Chat? = runCatching { chat(JSONObject(file.readText())) }.getOrNull()

    /** The server has the copies, so only the latest stay here. */
    private fun forgetOld() = all().filter(Chat::copied).drop(KEPT).forEach { File(folder, "${it.id}.json").delete() }

    private fun json(chat: Chat) = JSONObject().put("id", chat.id).put("copied", chat.copied).put("lines", json(chat.lines))

    private fun json(chat: ServerChat) = JSONObject().put("id", chat.id).put("replaces", chat.replaces).put("placed", chat.placed).put("lines", json(chat.lines))

    private fun json(lines: List<Line>) = JSONArray(lines.map { JSONObject().put("mine", it.mine).put("text", it.text).put("at", it.at).put("command", it.command).put("onServer", it.onServer) })

    private fun chat(json: JSONObject) = Chat(json.getString("id"), lines(json.getJSONArray("lines")), json.getBoolean("copied"))

    private fun serverChat(json: JSONObject) = ServerChat(json.getString("id"), lines(json.getJSONArray("lines")), json.getString("replaces"), json.getBoolean("placed"))

    private fun lines(json: JSONArray) = (0 until json.length()).map(json::getJSONObject).map { Line(it.getBoolean("mine"), it.getString("text"), it.getLong("at"), it.optBoolean("command"), it.optBoolean("onServer")) }

    companion object {
        const val QUIET_MS = 10 * 60_000L
        private const val KEPT = 20

        /** The whole chat is sent each time, so it must not grow for ever. */
        private const val MOST_LINES = 2_000
    }
}

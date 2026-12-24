package launcher.backend

import java.time.Instant
import launcher.contracts.Chat
import launcher.contracts.Model
import launcher.contracts.Offer
import launcher.contracts.Passage
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Server
import launcher.contracts.Use
import launcher.contracts.Wire
import org.json.JSONArray
import org.json.JSONObject

/** What LocalAI keeps for the launcher: its models, the Launcher project with its memory and chats, and Knowledge. */
class Library(private val wire: Wire) {

    /** The models that are switched on, and what each is for. */
    suspend fun models(): List<Model> = wire.json("GET", "/api/models/capabilities").optJSONArray("data").objects()
        .filterNot { it.optBoolean("disabled") }
        .map { Model(it.getString("id"), uses(it.optJSONArray("capabilities").texts())) }

    private fun uses(flags: List<String>) = USES.filterKeys { it in flags }.values.toSet()

    /** The id of the Launcher project: [known] while it still exists, else the one with that name, else a new one. */
    suspend fun project(known: String): String {
        val projects = wire.json("GET", PROJECTS).optJSONArray("projects").objects()
        val project = projects.find { it.getString("id") == known } ?: projects.find { it.text("name") == NAME && it.text("status") in setOf("", "active") } ?: create()
        return project.getString("id")
    }

    private suspend fun create() = wire.json("POST", PROJECTS, JSONObject().put("name", NAME).put("description", "Chats from the launcher on your phone"))

    /** What the assistant should remember: the project's index, which every chat in it reads too. */
    suspend fun memory(project: String): String = wire.json("GET", "$PROJECTS/${encoded(project)}/memory").text("index")

    suspend fun saveMemory(project: String, text: String) {
        wire.json("PUT", "$PROJECTS/${encoded(project)}/memory/index.md", JSONObject().put("content", text))
    }

    /** Copies [chat] to the server and gives its id there. It is in no project yet: see [moveChat]. */
    suspend fun importChat(chat: Chat, model: String): String = wire.json("POST", "/api/chats/import", JSONObject().put("chat", chatFile(chat, model)).put("model", model)).getString("id")

    suspend fun moveChat(remoteId: String, project: String) {
        wire.json("PUT", "/api/chats/${encoded(remoteId)}/project", JSONObject().put("project_id", project))
    }

    private fun chatFile(chat: Chat, model: String) = JSONObject().put("version", 1).put("title", title(chat)).put("model", model)
        .put("messages", JSONArray(chat.lines.map { JSONObject().put("role", if (it.mine) "user" else "assistant").put("text", it.text).put("at", Instant.ofEpochMilli(it.at).toString()) }))

    /** The first thing that was asked, short enough for the server's limit of 80 letters. */
    private fun title(chat: Chat) = chat.lines.firstOrNull { it.mine }?.text?.replace(Regex("\\s+"), " ")?.take(60)?.trim().orEmpty().ifEmpty { NAME }

    /** The passages in all Knowledge collections that best match [words]. */
    suspend fun search(words: String): List<Passage> =
        wire.json("GET", COLLECTIONS).optJSONArray("collections").texts().take(MOST_COLLECTIONS).flatMap { search(it, words) }

    private suspend fun search(collection: String, words: String) =
        wire.json("POST", "$COLLECTIONS/${encoded(collection)}/search", JSONObject().put("query", words).put("max_results", 3)).optJSONArray("results").objects()
            .map { Passage(it.text("content").ifBlank { it.text("text") }.take(PASSAGE_LETTERS), source(it.optJSONObject("metadata")).ifBlank { collection }) }

    private fun source(about: JSONObject?) = listOf("title", "filename", "file", "source").firstNotNullOfOrNull { about?.text(it)?.ifBlank { null } }.orEmpty()

    /** The model files that the person put into the folder "Models" of their files on the server. There may be no such folder. */
    suspend fun modelFiles(server: Server): List<Offer> = try {
        wire.json("GET", "$FILES?path=${encoded(MODELS)}").optJSONArray("entries").objects().filter { file -> ENDINGS.any(file.text("name")::endsWith) }
            .map { Offer(it.text("name"), server.address.trimEnd('/') + "$FILES/content?path=${encoded(MODELS + "/" + it.text("name"))}", bytes = it.optLong("size")) }
    } catch (none: Problem) {
        if ((none.cause as? Refused)?.code == 404) emptyList() else throw none
    }

    private companion object {
        const val FILES = "/api/chats/files"
        const val MODELS = "/Models"
        val ENDINGS = listOf(".gguf", ".tar.bz2")
        const val NAME = "Launcher"
        const val PROJECTS = "/api/chats/projects"
        const val COLLECTIONS = "/api/collections"
        const val MOST_COLLECTIONS = 8
        const val PASSAGE_LETTERS = 1_500
        val USES = mapOf("FLAG_CHAT" to Use.CHAT, "FLAG_TRANSCRIPT" to Use.HEAR, "FLAG_TTS" to Use.SPEAK)
    }
}

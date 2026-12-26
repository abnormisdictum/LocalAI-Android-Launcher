package launcher.app

import android.util.Log
import launcher.contracts.App
import launcher.contracts.AppMenu
import launcher.contracts.Chat
import launcher.contracts.Choices
import launcher.contracts.Model
import launcher.contracts.PhoneUse
import launcher.contracts.Problem
import launcher.contracts.Server
import launcher.contracts.ServerChat
import launcher.contracts.ServerCheck
import launcher.contracts.Use
import launcher.contracts.View
import launcher.contracts.firstFor

/** Keeps what the launcher knows up to date: choices, apps, the server's models, the memory, and the copies of chats on the server. */
class Upkeep(private val modules: Modules) {
    private var scannedAt = 0L
    private var refreshedAt = 0L

    fun loadChoices() {
        val choices = modules.settings.use { it.read() }
        show { it.copy(choices = choices) }
    }

    /** Changes the person's choices, on the screen and on the phone. */
    fun choose(change: (Choices) -> Choices): Choices {
        val choices = change(modules.settings.use { it.read() })
        modules.settings.use { it.write(choices) }
        show { it.copy(choices = choices) }
        return choices
    }

    /** Reads the list of apps, then what each offers. The list shows as soon as it is there. */
    fun scanApps() {
        val apps = modules.scanner.use { it.apps() }
        show { it.copy(apps = apps) }
        scannedAt = System.currentTimeMillis()
        if (modules.settings.use { it.read() }.pinned.isEmpty()) choose { choices -> choices.copy(pinned = modules.scanner.use { it.usual() }) }
        modules.shortcuts = apps.flatMap { app -> modules.scanner.use { it.shortcuts(app) } }
    }

    /** Apps are watched while the launcher runs; once a day, a full scan catches what was missed. */
    fun scanDaily() {
        if (System.currentTimeMillis() - scannedAt > DAY_MS) scanApps()
    }

    fun menu(app: App) {
        val shortcuts = modules.scanner.use { it.shortcuts(app) }
        show { it.copy(menu = AppMenu(app, shortcuts, app.id in it.choices.pinned)) }
    }

    /** Takes [server] as the one server from now on and looks what it has. What belonged to another server is forgotten. */
    suspend fun connect(server: Server) {
        if (server.address != modules.settings.use { it.read() }.server?.address) modules.chats.use { it.forgetServer() }
        choose { if (it.server?.address == server.address) it.copy(server = server) else it.copy(server = server, projectId = "", chatModel = "", hearModel = "", speakModel = "", voice = "", agent = null, agentChat = "") }
        checkServer()
    }

    /** Reads the server's models, and picks one for each use that has none. What was known stays on the screen meanwhile, so that no list closes under a finger. */
    suspend fun checkServer() {
        show { it.copy(check = it.check.copy(busy = true, problem = "")) }
        val check = try {
            val models = modules.library.use { it.models() }
            pickModels(models)
            val voices = modules.library.use { it.voices(models) }
            choose { if (it.voice.isEmpty()) it.copy(voice = voices.firstFor(it.speakModel)) else it }
            ServerCheck(models = models, voices = voices, agents = modules.agents.use { it.all() })
        } catch (problem: Problem) {
            ServerCheck(problem = problem.message)
        }
        show { it.copy(check = check) }
    }

    /** Makes sure that the server's model for [use] is known, as it isn't when the server was away at the start. The phone may do without. */
    suspend fun needModel(use: Use) {
        val choices = modules.settings.use { it.read() }
        if (phoneAlone(use, choices) || chosen(use, choices).isNotEmpty()) return
        try {
            if (choices.server == null) throw Problem("Connect to your LocalAI server first, in Settings.", unreachable = true)
            modules.library.use { it.models() }.let(::pickModels)
        } catch (away: Problem) {
            if (!away.unreachable || !modules.phoneCan(use)) throw away
        }
    }

    /** Has the server load its model for [use], unless the phone does that by itself. It only saves time, so nothing is said when it can't. */
    suspend fun warmUp(use: Use) {
        val choices = modules.settings.use { it.read() }
        val model = chosen(use, choices)
        if (model.isEmpty() || phoneAlone(use, choices)) return
        try { modules.library.use { it.load(model) } } catch (cannot: Problem) { Log.i("Launcher", "The server didn't load its model for $use early", cannot) }
    }

    private fun phoneAlone(use: Use, choices: Choices) = modules.phoneCan(use) && choices.phoneUse[use] == PhoneUse.ALWAYS

    private fun chosen(use: Use, choices: Choices) = when (use) {
        Use.CHAT -> choices.chatModel
        Use.HEAR -> choices.hearModel
        Use.SPEAK -> choices.speakModel
    }

    private fun pickModels(models: List<Model>) = choose { it.copy(chatModel = pick(it.chatModel, Use.CHAT, models), hearModel = pick(it.hearModel, Use.HEAR, models), speakModel = pick(it.speakModel, Use.SPEAK, models)) }

    private fun pick(chosen: String, use: Use, models: List<Model>): String {
        val fitting = models.filter { use in it.uses }.map(Model::id)
        return if (chosen in fitting) chosen else fitting.firstOrNull().orEmpty()
    }

    /** Reads the memory again and copies finished chats, now and then. Without the server, both wait for the next time. */
    suspend fun refresh() {
        val now = System.currentTimeMillis()
        if (modules.settings.use { it.read() }.server == null || now - refreshedAt < REFRESH_MS) return
        refreshedAt = now
        try {
            val memory = modules.library.use { it.memory(project()) }
            modules.memory.use { it.keep(memory) }
            copyChats(now)
        } catch (away: Problem) {
            if (!away.unreachable) throw away
        }
    }

    suspend fun remember(note: String) {
        val project = project()
        // Chats on the server write to the memory too, so it is read again just before.
        val memory = modules.library.use { it.memory(project) }
        val whole = modules.memory.use { it.with(memory, note) }
        modules.library.use { it.saveMemory(project, whole) }
        modules.memory.use { it.keep(whole) }
    }

    /** The Launcher project's id. It is kept, so that renaming the project on the server doesn't make a second one. */
    suspend fun project(): String {
        val known = modules.settings.use { it.read() }.projectId
        return modules.library.use { it.project(known) }.also { id -> if (id != known) choose { it.copy(projectId = id) } }
    }

    private suspend fun copyChats(now: Long) {
        settle()
        modules.chats.use { it.toCopy(now) }.forEach { copy(it) }
    }

    /** Copies [chat] into the chat on the server it belongs to. LocalAI can't add to a chat, so a longer one takes its place. */
    private suspend fun copy(chat: Chat) {
        val choices = modules.settings.use { it.read() }
        val lines = chat.lines.filter { !it.onServer && (choices.saveCommands || !it.command) }
        if (lines.isNotEmpty()) {
            val before = modules.chats.use { chats -> chats.onServer()?.takeIf { chats.belong(lines, it, choices.chatMinutes) } }?.takeIf { there -> modules.library.use { it.isUntouched(there.id) } }
            val all = before?.lines.orEmpty() + lines
            val id = modules.library.use { it.importChat(all, choices.chatModel) }
            modules.chats.use { it.keep(ServerChat(id, all, replaces = before?.id.orEmpty())) }
        }
        modules.chats.use { it.save(chat.copy(copied = true)) }
        settle()
    }

    /** Puts the latest chat on the server into the Launcher project and removes the one it replaces, also when a dropped connection left that undone. */
    private suspend fun settle() {
        val chat = modules.chats.use { it.onServer() } ?: return
        if (chat.placed && chat.replaces.isEmpty()) return
        val project = project()
        modules.library.use { it.moveChat(chat.id, project) }
        if (chat.replaces.isNotEmpty() && modules.library.use { it.isUntouched(chat.replaces) }) modules.library.use { it.deleteChat(chat.replaces) }
        modules.chats.use { it.keep(chat.copy(replaces = "", placed = true)) }
    }

    private fun show(change: (View) -> View) = modules.communication.use { it.show(change) }

    private companion object {
        const val DAY_MS = 24 * 60 * 60_000L
        const val REFRESH_MS = 5 * 60_000L
    }
}

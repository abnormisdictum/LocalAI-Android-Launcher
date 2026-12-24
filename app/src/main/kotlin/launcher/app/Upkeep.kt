package launcher.app

import launcher.contracts.App
import launcher.contracts.AppMenu
import launcher.contracts.Chat
import launcher.contracts.Choices
import launcher.contracts.Model
import launcher.contracts.PhoneUse
import launcher.contracts.Problem
import launcher.contracts.Server
import launcher.contracts.ServerCheck
import launcher.contracts.Use
import launcher.contracts.View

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
        choose { if (it.server?.address == server.address) it.copy(server = server) else it.copy(server = server, projectId = "", chatModel = "", hearModel = "", speakModel = "", voice = "") }
        checkServer()
    }

    /** Reads the server's models, and picks one for each use that has none. */
    suspend fun checkServer() {
        show { it.copy(check = ServerCheck(busy = true)) }
        val check = try {
            val models = modules.library.use { it.models() }
            pickModels(models)
            ServerCheck(models = models)
        } catch (problem: Problem) {
            ServerCheck(problem = problem.message)
        }
        show { it.copy(check = check) }
    }

    /** Makes sure that the server's model for [use] is known, as it isn't when the server was away at the start. The phone may do without. */
    suspend fun needModel(use: Use) {
        val choices = modules.settings.use { it.read() }
        if (modules.phoneCan(use) && choices.phoneUse[use] == PhoneUse.ALWAYS || chosen(use, choices).isNotEmpty()) return
        try {
            if (choices.server == null) throw Problem("Connect to your LocalAI server first, in Settings.", unreachable = true)
            modules.library.use { it.models() }.let(::pickModels)
        } catch (away: Problem) {
            if (!away.unreachable || !modules.phoneCan(use)) throw away
        }
    }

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
    private suspend fun project(): String {
        val known = modules.settings.use { it.read() }.projectId
        return modules.library.use { it.project(known) }.also { id -> if (id != known) choose { it.copy(projectId = id) } }
    }

    private suspend fun copyChats(now: Long) = modules.chats.use { it.toCopy(now) }.forEach { copy(it) }

    /** Copies [chat] in two steps, and notes each, so that a dropped connection never makes a second copy. */
    private suspend fun copy(chat: Chat) {
        val model = modules.settings.use { it.read() }.chatModel
        val there = if (chat.remoteId.isNotEmpty()) chat else chat.copy(remoteId = modules.library.use { it.importChat(chat, model) })
        modules.chats.use { it.save(there) }
        val project = project()
        modules.library.use { it.moveChat(there.remoteId, project) }
        modules.chats.use { it.save(there.copy(copied = true)) }
    }

    private fun show(change: (View) -> View) = modules.communication.use { it.show(change) }

    private companion object {
        const val DAY_MS = 24 * 60 * 60_000L
        const val REFRESH_MS = 5 * 60_000L
    }
}

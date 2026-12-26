package launcher.app

import android.content.Context
import android.os.SystemClock
import java.io.File
import java.io.InputStream
import java.util.concurrent.atomic.AtomicBoolean
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.backend.Agents
import launcher.backend.Library
import launcher.backend.Models
import launcher.backend.ServerMind
import launcher.bubble.Bubble
import launcher.calendar.PhoneCalendar
import launcher.calls.Calls
import launcher.catalogue.Catalogue
import launcher.chats.Chats
import launcher.communication.Communication
import launcher.connection.ConnectionManager
import launcher.contacts.Contacts
import launcher.contracts.Event
import launcher.contracts.Mind
import launcher.contracts.PhoneUse
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Shortcut
import launcher.contracts.Use
import launcher.contracts.View
import launcher.contracts.WebRequest
import launcher.contracts.Wire
import launcher.deeplink.DeepLinks
import launcher.downloads.Downloads
import launcher.drawing.fillBubble
import launcher.engine.PhoneMind
import launcher.engine.SpeechDetector
import launcher.engine.WakeWord
import launcher.logbook.Logbook
import launcher.memory.Memory
import launcher.models.ModelStore
import launcher.notifications.Notifications
import launcher.phonesettings.PhoneSettings
import launcher.presence.Presence
import launcher.router.DataRouter
import launcher.scanner.AppScanner
import launcher.security.Security
import launcher.settings.SettingsHandler
import launcher.sound.SoundBox
import launcher.texts.Texts
import launcher.translator.Translator
import launcher.widgets.Widgets

/** Every module, each in its own [Slot]. This is the only place that knows how they are made and what each is handed. */
class Modules(context: Context, private val view: MutableStateFlow<View>, on: (Event) -> Unit) {
    /** What apps offer, as of the last scan. */
    @Volatile var shortcuts: List<Shortcut> = emptyList()

    private val slots = mutableListOf<Slot<*>>()

    val logbook: Slot<Logbook> = slot("Debug log") { Logbook(context, { view.value.choices.verbose }) { view.value.choices.server?.let { listOf(it.apiKey, hostOf(it.address)) }.orEmpty() } }
    val settings = slot("Settings") { SettingsHandler(context) }
    val connection = slot("Connection manager") { ConnectionManager { view.value.choices.server } }
    val library = slot("LocalAI") { Library(wire) }
    val agents = slot("Agent on your server") { Agents(wire) }
    val router = slot("Data router") { DataRouter(ServerMind(wire, ::models), ::phoneMind) { view.value.choices.phoneUse.getValue(it) } }
    val phoneMind = slot("AI on the phone") { PhoneMind(context, ::modelFile) }
    val store = slot("Models on the phone") { ModelStore(File(context.filesDir, "models")) }
    val downloads = slot("Download manager") { Downloads(File(context.filesDir, "downloads.json")) { change -> view.update { it.copy(offline = it.offline.copy(downloads = change(it.offline.downloads))) } } }
    val communication = slot("Conversation") { Communication(view) }
    val sound = slot("Sound") { SoundBox(context) }
    val engine = slot("Listening") { SpeechDetector(context.assets) }
    val wakeWord = slot("Wake word") { WakeWord(context.assets) }
    val presence = slot("Staying awake") { Presence(context) }
    val scanner = slot("App scanner") { AppScanner(context) }
    val catalogue = slot("Actions") { Catalogue({ view.value.apps }, agent = { view.value.choices.agent?.name.orEmpty() }) { shortcuts } }
    val security = slot("Security") { Security() }
    val translator = slot("Translator") { Translator() }
    val links = slot("App links") { DeepLinks(context) }
    val contacts = slot("Contacts") { Contacts(context) }
    val calls = slot("Calls") { Calls(context) }
    val calendar = slot("Calendar") { PhoneCalendar(context) }
    val texts = slot("Texts") { Texts(context) }
    val notifications = slot("Notifications") { Notifications(context) }
    val phoneSettings = slot("Phone settings") { PhoneSettings(context) }
    val widgets = slot("Widgets") { Widgets(context) }
    val bubble = slot("Bubble") { Bubble(context, { left -> view.update { it.copy(bubbleLeft = left) } }) { window -> fillBubble(window, view, on) } }
    val chats = slot("Chats") { Chats(File(context.filesDir, "chats")) }
    val memory = slot("Memory") { Memory(File(context.filesDir, "memory.md")) }

    val all: List<Slot<*>> get() = slots

    fun tryAgain(name: String) = slots.first { it.name == name }.tryAgain()

    private fun <M : Any> slot(name: String, make: () -> M) = Slot(name, ::showBroken, ::note, make).also(slots::add)

    /** "home.example" from "https://home.example:8080/ai". */
    private fun hostOf(address: String) = address.substringAfter("://").substringBefore('/').substringBefore(':')

    /** Notes [text] in the debug log. It can fail like any module, and then the launcher goes on without. */
    fun note(text: String, fault: Throwable? = null) { try { logbook.use { it.note(text, fault) } } catch (_: Problem) { } }

    /** As [note], for a small [step] that only a verbose log has. It must not hold the person's words. */
    fun detail(step: String) { try { logbook.use { it.detail(step) } } catch (_: Problem) { } }

    /** Starts timing [what]. The first call of what it gives notes how long that took. */
    fun stopwatch(what: String): () -> Unit {
        val start = SystemClock.elapsedRealtime()
        val told = AtomicBoolean()
        return { if (told.compareAndSet(false, true)) detail("$what after ${SystemClock.elapsedRealtime() - start} ms") }
    }

    private fun showBroken() = view.update { now -> now.copy(broken = slots.filter { it.broken }.map { it.name }) }

    private fun modelFile(use: Use): File? = store.use { it.file(use) }

    /** The phone's own engines, for a [use] that they have a model for. */
    private fun phoneMind(use: Use): Mind? = if (modelFile(use) == null) null else phoneMind.use { it }

    /** Whether the phone may answer for [use] when the server can't. */
    fun phoneCan(use: Use) = view.value.choices.phoneUse[use] != PhoneUse.NEVER && modelFile(use) != null

    private fun models() = view.value.choices.let { Models(it.chatModel, it.hearModel, it.speakModel, it.voice) }

    /** What backend communication sends goes through the connection manager, and no other way. */
    private val wire = object : Wire {
        override suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T {
            val what = "${request.method} ${request.path.substringBefore('?')}"
            val start = SystemClock.elapsedRealtime()
            detail("Asking the server: $what")
            return try {
                connection.use { it.send(request, read) }.also { detail("The server answered $what after ${SystemClock.elapsedRealtime() - start} ms") }
            } catch (failure: Throwable) {
                detail("No answer to $what after ${SystemClock.elapsedRealtime() - start} ms: ${failure.javaClass.simpleName} ${(failure as? Refused)?.code ?: ""}")
                throw failure
            }
        }
    }
}

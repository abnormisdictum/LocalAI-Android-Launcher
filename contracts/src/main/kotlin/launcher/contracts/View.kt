package launcher.contracts

enum class Page { SETUP, HOME, DRAWER, SETTINGS, SERVER, TALKING, ACCESS, THEME, DRAWER_STYLE, WISHES, WAKE, WIDGETS, ADD_WIDGET, CONNECTIONS, CHATS, CALENDARS, HOME_APP, LOG }

/** A question on the screen that waits for the person. */
sealed interface Card {
    /** [details] are label and value pairs, shown exactly as they will be used. */
    data class Confirm(val title: String, val details: List<Pair<String, String>>, val yes: String, val no: String) : Card
    data class Choose(val title: String, val options: List<String>) : Card
}

/** How checking the server went, while its page is open. */
data class ServerCheck(val busy: Boolean = false, val models: List<Model> = emptyList(), val voices: List<ServerVoice> = emptyList(), val agents: List<Agent> = emptyList(), val problem: String = "")

/** Everything there is to draw. */
data class View(
    val page: Page = Page.HOME,
    val lines: List<Line> = emptyList(),
    val writing: String = "",
    val doing: String = "",
    val listening: Boolean = false,
    val loudness: Float = 0f,
    val notice: String = "",
    val card: Card? = null,
    val apps: List<App> = emptyList(),
    val menu: AppMenu? = null,
    val widgetOffers: List<WidgetOffer> = emptyList(),
    val choices: Choices = Choices(),
    val check: ServerCheck = ServerCheck(),
    val visits: List<Visit> = emptyList(),
    val granted: Set<Access> = emptySet(),
    val offered: Set<Access> = Access.entries.toSet(),
    val isHome: Boolean = false,
    /** Whether the launcher is on the screen, and whether the phone is unlocked and in use. */
    val onScreen: Boolean = false,
    val awake: Boolean = true,
    /** Whether the assistant floats over another app, and on which side. */
    val bubble: Boolean = false,
    val bubbleLeft: Boolean = false,
    val broken: List<String> = emptyList(),
    val offline: Offline = Offline(),
    val calendars: List<OwnCalendar> = emptyList(),
    /** The debug log, while its page is open. */
    val log: String = "",
)

/** What a long press on an app's icon shows. */
data class AppMenu(val app: App, val shortcuts: List<Shortcut>, val pinned: Boolean)

/** Everything the person can do on the screen. */
sealed interface Event {
    data class Ask(val words: String) : Event
    data object Speak : Event
    data object DoneSpeaking : Event
    data object Stop : Event
    data class Answer(val yes: Boolean) : Event
    data class Pick(val index: Int) : Event
    data class Go(val page: Page) : Event
    data object NewChat : Event
    data object CloseBubble : Event

    /** From the bubble to the whole launcher. */
    data object ComeBack : Event
    data object ReadNotice : Event
    data class Open(val app: App) : Event
    data class LongPress(val app: App) : Event
    data object CloseMenu : Event
    data class OpenShortcut(val shortcut: Shortcut) : Event
    data class Pin(val app: App, val on: Boolean) : Event
    data class AboutApp(val app: App) : Event
    data class AddWidget(val offer: WidgetOffer) : Event
    data class RemoveWidget(val widget: PlacedWidget) : Event
    data class Connect(val server: Server) : Event
    data class Choose(val choices: Choices) : Event
    data object TryVoice : Event
    data class Allow(val access: Access) : Event
    data class OpenSettings(val page: SettingsPage) : Event
    data object BecomeHome : Event
    data class Fetch(val offer: Offer) : Event
    data class StopFetch(val offer: Offer) : Event
    data object PickModel : Event
    data class Drop(val use: Use) : Event
    data object ShareLog : Event
    data object ClearLog : Event
    data class TryAgain(val module: String) : Event
}

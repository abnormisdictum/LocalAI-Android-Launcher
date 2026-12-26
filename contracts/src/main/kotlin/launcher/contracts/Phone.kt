package launcher.contracts

/** An app that has an icon. */
data class App(val id: String, val label: String)

/** Something an app offers when its icon is pressed long. */
data class Shortcut(val app: App, val id: String, val label: String)

/** Someone to call or write to. An empty [number] is still to be found in the contacts. */
data class Person(val name: String, val number: String = "", val kind: String = "")

/** A text message or missed call that arrived. */
data class Arrived(val from: String, val text: String, val at: Long)

/** An address or command that another app opens; [app] is the only app that may answer, or "" for any. */
data class Link(val action: String, val address: String = "", val app: String = "", val extras: Map<String, Any> = emptyMap())

/** The pages of Android's settings the launcher can open. */
enum class SettingsPage { WIFI, BLUETOOTH, MOBILE_DATA, LOCATION, FLIGHT_MODE, DISPLAY, SOUND, BATTERY, APPS, HOME, ASSISTANT, THIS_APP, ALL }

/** Everything the launcher can be asked to do. Whatever isn't here can't be done, whoever asks. */
sealed interface Action {
    data class OpenApp(val app: App) : Action
    data class OpenShortcut(val shortcut: Shortcut) : Action
    data class Call(val to: Person) : Action

    /** Sends a text message. [text] is what will be sent; [original] is what it says when that was translated into [language]. */
    data class SendText(val to: Person, val text: String, val language: String = "", val original: String = "") : Action

    /** Fills in a WhatsApp message; the person presses Send there. */
    data class WriteWhatsApp(val to: Person, val text: String, val language: String = "", val original: String = "") : Action
    data class Timer(val seconds: Int, val label: String = "") : Action
    data class Alarm(val hour: Int, val minute: Int, val label: String = "") : Action
    data class Navigate(val place: String) : Action
    data class Play(val what: String, val app: App? = null) : Action
    data class SearchWeb(val words: String) : Action
    data class Volume(val percent: Int) : Action
    data class Brightness(val percent: Int) : Action
    data class Torch(val on: Boolean) : Action
    data class OpenSettings(val page: SettingsPage) : Action
    data class UseTheme(val theme: Theme) : Action
    data class Translate(val text: String, val language: String) : Action
    data class Remember(val note: String) : Action
    data class ReadTexts(val from: String = "") : Action
    data object MissedCalls : Action
    data class ReadNotifications(val from: String = "") : Action
    data class ClearNotifications(val from: String = "") : Action

    /** Answers a message through the reply box of its notification. The texts are as in [SendText]. */
    data class Reply(val to: Alert, val text: String, val language: String = "", val original: String = "") : Action
    data class ReadCalendar(val days: Days) : Action

    /** [calendar] is the one it goes to, once that is known. */
    data class AddAppointment(val what: Appointment, val calendar: OwnCalendar? = null) : Action
    data class SearchKnowledge(val words: String) : Action

    /** Gives [text] to the person's agent in its [chat] on the server, where it can search and use files. */
    data class AskAgent(val chat: String, val text: String) : Action
    data class FindAppActions(val words: String) : Action
}

/** Whether an action may be done. */
sealed interface Verdict {
    data object Go : Verdict

    /** Only after the person's yes. */
    data object Ask : Verdict
    data class No(val why: String) : Verdict
}

/** Whose words a chat has taken in: only the person's own, a stranger's from the web, or private ones from this phone. */
enum class Whose { OWN, STRANGE, PRIVATE }

/** The access Android asks the person about, for one feature each. */
enum class Access { MICROPHONE, CONTACTS, PHONE, MISSED_CALLS, SEND_TEXTS, READ_TEXTS, BRIGHTNESS, HOME_NETWORK, NOTIFY, CALENDAR, NOTIFICATIONS, BUBBLE }

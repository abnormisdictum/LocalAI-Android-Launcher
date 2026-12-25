package launcher.contracts

enum class Theme { FOLLOW_PHONE, LIGHT, DARK, BLACK, HIGH_CONTRAST, WALLPAPER }

/** When a model on the phone answers instead of the server's. */
enum class PhoneUse { NEVER, WHEN_AWAY, ALWAYS }

/** How the list of all apps looks. */
enum class DrawerStyle { LIST, NAMES, LETTERS, GRID, LARGE_GRID }

/** Everything the person chose in settings. [anyNetwork] allows downloads over mobile data. The server's key is kept apart and encrypted. */
data class Choices(
    val server: Server? = null,
    val chatModel: String = "",
    val hearModel: String = "",
    val speakModel: String = "",
    val voice: String = "",
    val speakReplies: Boolean = true,
    val tapOnly: Boolean = false,
    val theme: Theme = Theme.FOLLOW_PHONE,
    val pinned: List<String> = emptyList(),
    val setUp: Boolean = false,
    val projectId: String = "",
    /** Whether the server or the phone does it, for each use on its own. */
    val phoneUse: Map<Use, PhoneUse> = Use.entries.associateWith { PhoneUse.NEVER },
    val anyNetwork: Boolean = false,
    val drawer: DrawerStyle = DrawerStyle.LIST,
    /** How the AI should talk and behave, in the person's own words. */
    val wishes: String = "",
    val widgets: List<PlacedWidget> = emptyList(),
    val wake: Wake = Wake.NEVER,
    val wakeWords: String = "Hey Luna",
    val pause: Pause = Pause.NORMAL,
    /** Whether it listens again after a spoken answer, until nothing more is said. */
    val keepListening: Boolean = false,
    /** For how long conversations are put together in one chat on the server, from its first words on. */
    val chatMinutes: Int = 24 * 60,
    /** Whether the server also keeps what the launcher did by itself, without the AI. */
    val saveCommands: Boolean = false,
    /** The calendars that the launcher leaves out, by number. */
    val calendarsOff: Set<Long> = emptySet(),
    /** The calendar that new appointments go to; null until the person chose one. */
    val calendarToFill: Long? = null,
    /** The agent on the server that the assistant asks for what it can't do itself. */
    val agent: Agent? = null,
    /** The chat with that agent, and when it began. */
    val agentChat: String = "",
    val agentChatAt: Long = 0,
    /** Whether the debug log has every small step. */
    val verbose: Boolean = false,
)

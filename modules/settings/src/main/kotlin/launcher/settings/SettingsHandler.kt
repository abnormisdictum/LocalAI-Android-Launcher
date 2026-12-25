package launcher.settings

import android.content.Context
import android.content.SharedPreferences
import launcher.contracts.Agent
import launcher.contracts.Choices
import launcher.contracts.DrawerStyle
import launcher.contracts.Pause
import launcher.contracts.PhoneUse
import launcher.contracts.PlacedWidget
import launcher.contracts.Server
import launcher.contracts.Theme
import launcher.contracts.Use
import launcher.contracts.Wake

/** Keeps the person's choices on the phone, with the server's key encrypted by [lock] and read again by [open]. */
class SettingsHandler internal constructor(private val store: SharedPreferences, private val lock: (String) -> String, private val open: (String) -> String) {

    constructor(context: Context) : this(context.getSharedPreferences("choices", Context.MODE_PRIVATE), Vault()::lock, Vault()::open)

    fun read(): Choices = Choices(
        server = server(),
        chatModel = text("chatModel"),
        hearModel = text("hearModel"),
        speakModel = text("speakModel"),
        voice = text("voice"),
        speakReplies = store.getBoolean("speakReplies", true),
        tapOnly = store.getBoolean("tapOnly", false),
        theme = Theme.entries.find { it.name == text("theme") } ?: Theme.FOLLOW_PHONE,
        pinned = text("pinned").split(' ').filter(String::isNotEmpty),
        setUp = store.getBoolean("setUp", false),
        projectId = text("projectId"),
        phoneUse = Use.entries.associateWith(::phoneUse),
        anyNetwork = store.getBoolean("anyNetwork", false),
        drawer = DrawerStyle.entries.find { it.name == text("drawer") } ?: DrawerStyle.LIST,
        wishes = text("wishes"),
        widgets = text("widgets").lines().mapNotNull(::widget),
        wake = Wake.entries.find { it.name == text("wake") } ?: Wake.NEVER,
        wakeWords = text("wakeWords").ifEmpty { Choices().wakeWords },
        pause = Pause.entries.find { it.name == text("pause") } ?: Pause.NORMAL,
        keepListening = store.getBoolean("keepListening", false),
        chatMinutes = store.getInt("chatMinutes", Choices().chatMinutes),
        saveCommands = store.getBoolean("saveCommands", false),
        calendarsOff = text("calendarsOff").split(' ').mapNotNull(String::toLongOrNull).toSet(),
        calendarToFill = text("calendarToFill").toLongOrNull(),
        agent = text("agent").ifEmpty { null }?.let { Agent(it, text("agentName"), text("agentProject")) },
        agentChat = text("agentChat"),
        agentChatAt = store.getLong("agentChatAt", 0),
        verbose = store.getBoolean("verbose", false),
    )

    fun write(choices: Choices) = store.edit().run {
        putString("address", choices.server?.address.orEmpty())
        putString("key", choices.server?.apiKey.orEmpty().let { if (it.isEmpty()) "" else lock(it) })
        putBoolean("plainAllowed", choices.server?.plainAllowed == true)
        putString("chatModel", choices.chatModel)
        putString("hearModel", choices.hearModel)
        putString("speakModel", choices.speakModel)
        putString("voice", choices.voice)
        putBoolean("speakReplies", choices.speakReplies)
        putBoolean("tapOnly", choices.tapOnly)
        putString("theme", choices.theme.name)
        putString("pinned", choices.pinned.joinToString(" "))
        putBoolean("setUp", choices.setUp)
        putString("projectId", choices.projectId)
        choices.phoneUse.forEach { (use, phoneUse) -> putString("phoneUse.$use", phoneUse.name) }
        putBoolean("anyNetwork", choices.anyNetwork)
        putString("drawer", choices.drawer.name)
        putString("wishes", choices.wishes)
        putString("widgets", choices.widgets.joinToString("\n") { "${it.id} ${it.tall} ${it.name.replace('\n', ' ')}" })
        putString("wake", choices.wake.name)
        putString("wakeWords", choices.wakeWords)
        putString("pause", choices.pause.name)
        putBoolean("keepListening", choices.keepListening)
        putInt("chatMinutes", choices.chatMinutes)
        putBoolean("saveCommands", choices.saveCommands)
        putString("calendarsOff", choices.calendarsOff.joinToString(" "))
        putString("calendarToFill", choices.calendarToFill?.toString())
        putString("agent", choices.agent?.id)
        putString("agentName", choices.agent?.name)
        putString("agentProject", choices.agent?.project)
        putString("agentChat", choices.agentChat)
        putLong("agentChatAt", choices.agentChatAt)
        putBoolean("verbose", choices.verbose)
        apply()
    }

    /** Earlier versions had one choice for all uses: it counts for each until that has its own. */
    private fun phoneUse(use: Use) = text("phoneUse.$use").ifEmpty { text("phoneUse") }.let { name -> PhoneUse.entries.find { it.name == name } } ?: PhoneUse.NEVER

    /** A widget from its line: number, height and name. */
    private fun widget(line: String): PlacedWidget? = line.split(' ', limit = 3).takeIf { it.size == 3 }?.let { (id, tall, name) -> PlacedWidget(id.toInt(), name, tall.toInt()) }

    private fun server(): Server? = text("address").ifEmpty { null }?.let { Server(it, key(), store.getBoolean("plainAllowed", false)) }

    /** A key that can't be read any more, as after a reset of the phone's key storage, has to be entered again. */
    private fun key(): String = runCatching { text("key").let { if (it.isEmpty()) "" else open(it) } }.getOrDefault("")

    private fun text(name: String) = store.getString(name, null).orEmpty()
}

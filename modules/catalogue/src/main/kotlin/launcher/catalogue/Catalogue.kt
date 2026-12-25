package launcher.catalogue

import java.time.LocalDate
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.Link
import launcher.contracts.Shortcut
import launcher.contracts.Tool
import launcher.contracts.ToolCall

/** Everything the launcher can be asked to do, and which of it fits what someone said. It only knows the actions; others do them. */
class Catalogue(private val apps: () -> List<App>, today: () -> LocalDate = LocalDate::now, private val agent: () -> String = { "" }, private val shortcuts: () -> List<Shortcut>) {
    private val commands = Commands(apps, today)
    private val offers = Tools(apps, shortcuts, today)

    /** What the AI model may ask for: less when it is a [small] one, and the person's agent when there is one. */
    fun tools(small: Boolean): List<Tool> = (if (small) offers.few else offers.all) + listOfNotNull(agent().ifEmpty { null }?.let(::agentTool))

    /** The action a simple command asks for, or null when it takes an AI to understand it. */
    fun command(said: String): Action? = commands.read(said)

    /** The action a model asks for. */
    fun action(call: ToolCall): Action = offers.action(call)

    fun link(action: Action): Link? = linkFor(action, apps())

    /** The app actions that fit [words] best, one per line with the id to run it by. */
    fun find(words: String): String {
        val wanted = plain(words).split(' ').toSet()
        val fitting = shortcuts().map { it to fit(it, wanted) }.filter { it.second > 0 }.sortedByDescending { it.second }.take(MOST_FOUND)
        return if (fitting.isEmpty()) "No app action fits. You can still open an app." else fitting.joinToString("\n") { (shortcut, _) -> "${idOf(shortcut)}: ${shortcut.label} (${shortcut.app.label})" }
    }

    /** How many of the [wanted] words are in the shortcut's name or its app's. */
    private fun fit(shortcut: Shortcut, wanted: Set<String>) = plain(shortcut.label + " " + shortcut.app.label).split(' ').toSet().count { it in wanted }

    private companion object {
        const val MOST_FOUND = 12
    }
}

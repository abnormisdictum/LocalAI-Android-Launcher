package launcher.contracts

/** One line of a conversation as it is shown and saved: the person's or the assistant's. A [command] was done without the AI. [onServer] when it is in a chat with an agent there already. */
data class Line(val mine: Boolean, val text: String, val at: Long, val command: Boolean = false, val onServer: Boolean = false)

/** A conversation. [copied] is true once nothing of it is left to copy to the server. */
data class Chat(val id: String, val lines: List<Line> = emptyList(), val copied: Boolean = false) {
    val changed get() = lines.lastOrNull()?.at ?: 0
}

/**
 * The chat on the server that conversations are put together in: its [id] there and all its [lines].
 * It takes the place of the shorter chat [replaces]. [placed] is true once it is in the Launcher project.
 */
data class ServerChat(val id: String, val lines: List<Line>, val replaces: String = "", val placed: Boolean = false)

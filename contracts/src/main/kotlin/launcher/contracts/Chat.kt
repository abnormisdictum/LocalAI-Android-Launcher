package launcher.contracts

/** One line of a conversation as it is shown and saved: the person's or the assistant's. */
data class Line(val mine: Boolean, val text: String, val at: Long)

/**
 * A conversation. [remoteId] is its id on the server once it is there, and [copied] is true when it is
 * also in the Launcher project, so nothing is left to do.
 */
data class Chat(val id: String, val lines: List<Line> = emptyList(), val remoteId: String = "", val copied: Boolean = false) {
    val changed get() = lines.lastOrNull()?.at ?: 0
}

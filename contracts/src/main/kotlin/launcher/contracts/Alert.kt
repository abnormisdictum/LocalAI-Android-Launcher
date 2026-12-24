package launcher.contracts

/** A notification that waits on the phone. With an empty [key], it is still to be found by [from], a person or an app. */
data class Alert(val from: String, val key: String = "", val app: String = "", val text: String = "", val at: Long = 0, val canReply: Boolean = false)

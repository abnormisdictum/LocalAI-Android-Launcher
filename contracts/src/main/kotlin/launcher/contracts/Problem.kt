package launcher.contracts

/**
 * Something that can go wrong in normal use, such as a server that doesn't answer or a permission
 * that is missing. [message] is a sentence for the person. Any other exception out of a module is a
 * fault in that module, and the orchestrator restarts it. [unreachable] when the server can't do it
 * now, so the phone may.
 */
class Problem(override val message: String, val unreachable: Boolean = false, cause: Throwable? = null) : Exception(message, cause)

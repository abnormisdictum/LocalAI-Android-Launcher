package launcher.contracts

/** An agent that the person made on the server, with what it may use there. [project] is the one it belongs to, if any. */
data class Agent(val id: String, val name: String, val project: String = "")

package launcher.contracts

import java.io.InputStream

/** The one server the app talks to. [plainAllowed] is the person's yes to an address without encryption. */
data class Server(val address: String, val apiKey: String = "", val plainAllowed: Boolean = false) {
    /** Without the key: this may end up in an error's text. */
    override fun toString() = "Server($address)"
}

/** A request to the server: [path] starts with "/" and is added to its address. */
class WebRequest(val method: String, val path: String, val body: ByteArray? = null, val type: String = "application/json", val patienceMs: Int = 120_000)

/** The server said no: its status [code] and what it wrote. */
class Refused(val code: Int, val body: String) : Exception("The server answered $code")

/** The only way for a module to reach the server; the orchestrator hands it the connection manager's. */
interface Wire {
    /** Sends [request] and gives what [read] makes of the answer. */
    suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T
}

/** One host the app was connected to, and when last (milliseconds). */
data class Visit(val host: String, val at: Long)

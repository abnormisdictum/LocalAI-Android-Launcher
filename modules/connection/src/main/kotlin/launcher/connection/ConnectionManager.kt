package launcher.connection

import java.io.IOException
import java.io.InputStream
import java.net.HttpURLConnection
import java.net.URL
import java.util.concurrent.ConcurrentHashMap
import javax.net.ssl.SSLException
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import launcher.contracts.Problem
import launcher.contracts.Refused
import launcher.contracts.Server
import launcher.contracts.Visit
import launcher.contracts.WebRequest

/**
 * Opens every connection the app makes. All of them go to the server that [server] names now;
 * redirects are never followed, so nothing can lead anywhere else.
 */
class ConnectionManager(private val server: () -> Server?) {
    private val visits = ConcurrentHashMap<String, Long>()

    /** Sends [request] and gives what [read] makes of the answer. It never sends twice. */
    suspend fun <T> send(request: WebRequest, read: (InputStream) -> T): T = withContext(Dispatchers.IO) {
        val to = server() ?: throw Problem("Connect to your LocalAI server first, in Settings.")
        val connection = open(to, addressOf(to, request.path), request)
        whileWanted(connection) {
            write(connection, request)
            check(connection)
            connection.inputStream.use(read)
        }
    }

    /** The hosts the app was connected to, the latest first. */
    fun visits(): List<Visit> = visits.map { (host, at) -> Visit(host, at) }.sortedByDescending(Visit::at)

    private fun open(server: Server, address: URL, request: WebRequest): HttpURLConnection {
        visits[address.host] = System.currentTimeMillis()
        return (address.openConnection() as HttpURLConnection).apply {
            requestMethod = request.method
            instanceFollowRedirects = false
            useCaches = false
            connectTimeout = CONNECT_MS
            readTimeout = request.patienceMs
            if (server.apiKey.isNotBlank()) setRequestProperty("Authorization", "Bearer ${server.apiKey}")
        }
    }

    private fun write(connection: HttpURLConnection, request: WebRequest) {
        val body = request.body ?: return
        connection.doOutput = true
        connection.setRequestProperty("Content-Type", request.type)
        connection.outputStream.use { it.write(body) }
    }

    private fun check(connection: HttpURLConnection) {
        val code = connection.responseCode
        if (code !in 200..299) throw Refused(code, connection.errorStream?.use(::start).orEmpty())
    }

    /** The first part of an error page; the rest is of no use. */
    private fun start(page: InputStream) = CharArray(ERROR_LETTERS).let { letters -> String(letters, 0, page.reader().read(letters).coerceAtLeast(0)) }

    /** Runs [work], and closes [connection] the moment it is cancelled: a blocked read notices nothing else. */
    private suspend fun <T> whileWanted(connection: HttpURLConnection, work: () -> T): T = coroutineScope {
        val closer = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { connection.disconnect() } }
        try {
            work()
        } catch (failure: IOException) {
            ensureActive() // closed because it is no longer wanted: that is no failure
            throw problem(failure)
        } finally {
            closer.cancel()
        }
    }

    private fun problem(failure: IOException) = when (failure) {
        is SSLException -> Problem("Couldn't connect securely to your server.", cause = failure)
        else -> Problem("Your server isn't answering.", unreachable = true, cause = failure)
    }

    private companion object {
        const val CONNECT_MS = 8_000
        const val ERROR_LETTERS = 4_000
    }
}

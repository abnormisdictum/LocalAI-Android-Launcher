package launcher.connection

import java.io.File
import java.io.FileOutputStream
import java.net.HttpURLConnection
import java.net.URI
import java.net.URL
import launcher.contracts.Problem
import launcher.contracts.Server

/** Whether [link] is an address on [server] itself. */
internal fun isOn(server: Server, link: String) = link.startsWith(root(server) + "/")

internal fun root(server: Server) = server.address.trim().trimEnd('/')

/** The address of a file anywhere on the web, which has to be encrypted. */
internal fun fileAddress(link: String): URL {
    val address = runCatching { URI(link.trim()) }.getOrNull()
    if (address?.scheme != "https" || address.host == null || address.userInfo != null) throw Problem("A link to a model must start with https://")
    return address.toURL()
}

/** Where a download may go on after [from]: to the same host, or to where that host is known to keep its files. */
internal fun nextAddress(from: URL, location: String?): URL {
    val next = fileAddress(from.toURI().resolve(location.orEmpty()).toString())
    if (next.host != from.host && STORES[from.host].orEmpty().none(next.host::endsWith)) throw Problem("That link leads on to ${next.host}. The launcher doesn't follow it there.")
    return next
}

/** The SHA-256 fingerprint that Hugging Face gives with a file; "" from anyone else. */
internal fun publishedPrint(answer: HttpURLConnection) = answer.getHeaderField("X-Linked-Etag").orEmpty().trim('"').takeIf(Regex("[0-9a-f]{64}")::matches).orEmpty()

/** Writes what [answer] brings into [to], after what is there when it is the rest of that. */
internal fun receive(answer: HttpURLConnection, to: File, onBytes: (Long, Long) -> Unit) {
    val code = answer.responseCode
    if (code == ALL_HERE && to.length() > 0) return
    if (code !in 200..299) throw Problem(if (code == 404) "There is no file at that link." else "The file can't be downloaded: the other side answered $code.")
    val before = if (code == HttpURLConnection.HTTP_PARTIAL) to.length() else 0
    val coming = answer.contentLengthLong.coerceAtLeast(0)
    if (coming > to.absoluteFile.parentFile!!.usableSpace - SPARE_BYTES) throw Problem("There isn't enough free space on your phone.")
    FileOutputStream(to, before > 0).use { file ->
        val piece = ByteArray(1 shl 18)
        var bytes = before
        val source = answer.inputStream
        while (true) {
            val more = source.read(piece)
            if (more < 0) break
            file.write(piece, 0, more)
            bytes += more
            onBytes(bytes, if (coming == 0L) 0 else before + coming)
        }
    }
}

private val STORES = mapOf("huggingface.co" to listOf(".hf.co"), "github.com" to listOf("release-assets.githubusercontent.com", "objects.githubusercontent.com"))

/** The answer to a request for the rest of a file of which nothing is missing. */
private const val ALL_HERE = 416
private const val SPARE_BYTES = 300L shl 20

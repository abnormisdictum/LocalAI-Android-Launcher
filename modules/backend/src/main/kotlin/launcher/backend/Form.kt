package launcher.backend

import java.io.ByteArrayOutputStream

/** A multipart form, for sending a file. The names are the app's own, never someone else's words. */
internal class Form(private val boundary: String = "----launcher" + System.nanoTime()) {
    private val out = ByteArrayOutputStream()

    val type get() = "multipart/form-data; boundary=$boundary"

    fun field(name: String, value: String) = part("name=\"$name\"", value.toByteArray())

    fun file(name: String, fileName: String, type: String, content: ByteArray) = part("name=\"$name\"; filename=\"$fileName\"\r\nContent-Type: $type", content)

    fun bytes(): ByteArray = out.toByteArray() + "--$boundary--\r\n".toByteArray()

    private fun part(about: String, content: ByteArray): Form {
        out.write("--$boundary\r\nContent-Disposition: form-data; $about\r\n\r\n".toByteArray())
        out.write(content)
        out.write("\r\n".toByteArray())
        return this
    }
}

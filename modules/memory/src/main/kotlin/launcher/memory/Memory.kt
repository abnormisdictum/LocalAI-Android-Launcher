package launcher.memory

import java.io.File
import launcher.contracts.Problem

/** Keeps the phone's copy, in [file], of what the assistant should remember. The server has the original. */
class Memory(private val file: File) {
    fun read(): String = if (file.exists()) file.readText() else ""

    fun keep(text: String) {
        file.parentFile?.mkdirs()
        file.writeText(text)
    }

    /** [text] with [note] as a new last line, as long as LocalAI takes it. */
    fun with(text: String, note: String): String {
        val whole = (text.trimEnd() + "\n- " + note.replace(Regex("\\s+"), " ").trim()).trimStart()
        if (whole.toByteArray().size > MOST_BYTES) throw Problem("Memory is full. Shorten it in the Launcher project on your server first.")
        return whole
    }

    private companion object {
        /** LocalAI's limit for one memory file. */
        const val MOST_BYTES = 16 * 1024
    }
}

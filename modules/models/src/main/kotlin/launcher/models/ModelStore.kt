package launcher.models

import java.io.File
import java.io.InputStream
import java.security.MessageDigest
import launcher.contracts.Kept
import launcher.contracts.Problem
import launcher.contracts.Use

/** Keeps the models on the phone in [folder], one for each use: it checks a file, unpacks it, and puts it in the place of the one before. */
class ModelStore(private val folder: File) {

    val free: Long get() = folder.apply(File::mkdirs).usableSpace

    fun kept(): List<Kept> = Use.entries.mapNotNull { use -> file(use)?.let { Kept(use, it.name, it.walk().filter(File::isFile).sumOf(File::length)) } }

    /** The model for [use]: a file for the AI, a folder of files for speech. */
    fun file(use: Use): File? = File(folder, use.name).listFiles()?.singleOrNull()

    fun remove(use: Use) {
        File(folder, use.name).deleteRecursively()
    }

    /** Where the download of [link] goes. It stays there for a week when the download stops halfway, so that it can go on from there. */
    fun partOf(link: String): File {
        val part = File(folder.apply(File::mkdirs), "part-" + hex(MessageDigest.getInstance("SHA-256").digest(link.toByteArray())).take(16))
        folder.listFiles()?.filter { it.name.startsWith("part-") && it != part && System.currentTimeMillis() - it.lastModified() > WEEK_MS }?.forEach(File::delete)
        return part
    }

    /** Copies a file that the person chose on the phone to where a download would be. */
    fun copy(from: InputStream): File = partOf("chosen").also { part -> part.outputStream().use(from::copyTo) }

    /** Takes the whole file [part] in as the model [name], and says what it is for. [print] is the fingerprint it must have, "" when nobody knows. */
    fun keep(part: File, name: String, print: String): Use {
        try {
            if (print.isNotEmpty() && printOf(part) != print) throw Problem("The file isn't what its publisher promised, so it was deleted. Please try again.")
            return place(part, name)
        } finally {
            part.delete()
        }
    }

    private fun place(part: File, name: String): Use {
        val new = File(folder, "new").apply { deleteRecursively(); mkdirs() }
        try {
            val use = when (kindOf(part)) {
                Kind.GGUF -> Use.CHAT.also { if (!part.renameTo(File(new, safe(name)))) throw Problem("The model couldn't be stored.") }
                Kind.ARCHIVE -> File(new, safe(name)).let { unpack(part, it); useOf(it) }
                null -> throw Problem("This isn't a model the launcher can use. It takes .gguf files for the AI, and .tar.bz2 files from sherpa-onnx for speech.")
            }
            remove(use)
            if (!new.renameTo(File(folder, use.name))) throw Problem("The model couldn't be stored.")
            return use
        } finally {
            new.deleteRecursively()
        }
    }

    /** Letters, digits and dots only, so that a name can't lead to another folder. */
    private fun safe(name: String) = name.removeSuffix(".tar.bz2").removeSuffix(".gguf").replace(Regex("[^A-Za-z0-9._ -]"), "_").trim('.', ' ').take(80).ifEmpty { "Model" }

    private companion object {
        const val WEEK_MS = 7 * 24 * 60 * 60_000L
    }

    private enum class Kind { GGUF, ARCHIVE }

    /** What [file] is, by its first bytes rather than its name. */
    private fun kindOf(file: File): Kind? = file.inputStream().use { ByteArray(4).also(it::read).decodeToString() }.let { if (it == "GGUF") Kind.GGUF else if (it.startsWith("BZh")) Kind.ARCHIVE else null }
}

internal fun printOf(file: File): String {
    val digest = MessageDigest.getInstance("SHA-256")
    file.inputStream().use { source ->
        val piece = ByteArray(1 shl 18)
        while (true) { val more = source.read(piece); if (more < 0) break; digest.update(piece, 0, more) }
    }
    return hex(digest.digest())
}

private fun hex(bytes: ByteArray) = bytes.joinToString("") { "%02x".format(it) }

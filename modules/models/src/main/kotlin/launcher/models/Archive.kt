package launcher.models

import java.io.File
import java.io.IOException
import launcher.contracts.Problem
import launcher.contracts.Use
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveInputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorInputStream

/** Unpacks the .tar.bz2 file [archive] into [folder], without its own outer folder, its examples, and what there is a smaller version of. */
internal fun unpack(archive: File, folder: File) {
    try {
        TarArchiveInputStream(BZip2CompressorInputStream(archive.inputStream().buffered())).use { tar ->
            var room = MOST_BYTES
            generateSequence { tar.nextEntry }.filter { it.isFile }.take(MOST_FILES).forEach { entry ->
                val to = placeOf(entry, folder) ?: return@forEach
                room -= entry.size
                if (room < 0) throw Problem("This model is too large.")
                to.parentFile!!.mkdirs()
                to.outputStream().use(tar::copyTo)
            }
        }
    } catch (broken: IOException) {
        throw Problem("The file is damaged, or your phone is full.", cause = broken)
    }
    folder.listFiles().orEmpty().filter { it.name.endsWith(".int8.onnx") }.forEach { File(folder, it.name.replace(".int8.onnx", ".onnx")).delete() }
}

/** Where [entry] belongs in [folder], null when it isn't needed. An archive that wants to write elsewhere is refused. */
private fun placeOf(entry: TarArchiveEntry, folder: File): File? {
    val path = entry.name.removePrefix("./").substringAfter('/', "")
    if (path.isEmpty() || path.startsWith("test_wavs/")) return null
    val to = File(folder, path)
    if (!to.canonicalPath.startsWith(folder.canonicalPath + File.separator)) throw Problem("This archive tries to write outside its folder, so it was refused.")
    return to
}

/** What the unpacked model in [folder] is for, which shows in the names of its files. */
internal fun useOf(folder: File): Use {
    val names = folder.list().orEmpty().toList()
    return when {
        "tts.json" in names && names.any { it.startsWith("vocoder") } -> Use.SPEAK
        names.any { it.endsWith("tokens.txt") } && names.any { "decode" in it } && names.none { "joiner" in it } -> Use.HEAR
        else -> throw Problem("The launcher can't use this speech model. Moonshine and Whisper work for listening, and Supertonic for the voice.")
    }
}

private const val MOST_BYTES = 1L shl 30
private const val MOST_FILES = 5_000

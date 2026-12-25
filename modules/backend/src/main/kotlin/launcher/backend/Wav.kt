package launcher.backend

import java.io.EOFException
import java.io.InputStream
import java.nio.ByteBuffer
import java.nio.ByteOrder
import launcher.contracts.Problem
import launcher.contracts.Sound

/** A 16-bit WAV file of [sound]. */
internal fun encodeWav(sound: Sound): ByteArray {
    val size = sound.samples.size * 2
    val file = ByteBuffer.allocate(44 + size).order(ByteOrder.LITTLE_ENDIAN)
    file.put("RIFF".toByteArray()).putInt(36 + size).put("WAVE".toByteArray())
    file.put("fmt ".toByteArray()).putInt(16).putShort(1).putShort(1).putInt(sound.rate).putInt(sound.rate * 2).putShort(2).putShort(16)
    file.put("data".toByteArray()).putInt(size)
    sound.samples.forEach { file.putShort((it.coerceIn(-1f, 1f) * Short.MAX_VALUE).toInt().toShort()) }
    return file.array()
}

/** Reads the first channel of a 16-bit or 32-bit float WAV [file]; [onSound] gets each tenth of a second as soon as it is there. */
internal fun readWav(file: InputStream, onSound: (Sound) -> Unit) = try {
    if (name(file) != "RIFF" || file.exactly(8).let { String(it.array(), 4, 4) } != "WAVE") throw oddSound()
    var format = Format(1, 1, 16_000, 16)
    while (true) {
        val chunk = name(file)
        val size = file.exactly(4).int
        if (chunk == "data") {
            readSound(file, format, size, onSound)
            break
        }
        val content = file.exactly(size + size % 2)
        if (chunk == "fmt ") format = readFormat(content)
    }
} catch (_: EOFException) {
    throw Problem("The server's voice sent no sound.")
}

private class Format(val kind: Int, val channels: Int, val rate: Int, val bits: Int) {
    val frame = channels * bits / 8
}

private fun readFormat(chunk: ByteBuffer) = Format(chunk.getShort(0).toInt(), chunk.getShort(2).toInt().coerceAtLeast(1), chunk.getInt(4), chunk.getShort(14).toInt())

/** Reads [size] bytes of sound. A file that is made while it is sent leaves the size unknown (0 or all ones): then the sound runs to the end. */
private fun readSound(file: InputStream, format: Format, size: Int, onSound: (Sound) -> Unit) {
    if (format.frame == 0) throw oddSound()
    val whole = if (size > 0) size else Int.MAX_VALUE
    var have = 0
    while (have < whole) {
        val piece = file.atMost(minOf(format.rate / 10 * format.frame, whole - have))
        if (piece.remaining() < format.frame) break
        have += piece.remaining()
        onSound(Sound(readSamples(piece, format), format.rate))
    }
    if (have == 0) throw EOFException()
}

private fun readSamples(data: ByteBuffer, format: Format): FloatArray = when {
    format.kind != FLOAT && format.bits == 16 -> FloatArray(data.remaining() / format.frame) { data.getShort(it * format.frame) / 32768f }
    format.kind == FLOAT && format.bits == 32 -> FloatArray(data.remaining() / format.frame) { data.getFloat(it * format.frame) }
    else -> throw oddSound()
}

private fun oddSound() = Problem("The server's voice sent a kind of sound the app can't play.")

private fun name(file: InputStream) = String(file.exactly(4).array())

private fun InputStream.exactly(count: Int): ByteBuffer {
    if (count !in 0..MOST_ABOUT) throw oddSound()
    return atMost(count).also { if (it.remaining() < count) throw EOFException() }
}

/** The next [count] bytes, or what there is before the end. */
private fun InputStream.atMost(count: Int): ByteBuffer {
    val bytes = ByteArray(count)
    var have = 0
    while (have < count) {
        val more = read(bytes, have, count - have)
        if (more < 0) break
        have += more
    }
    return ByteBuffer.wrap(bytes, 0, have).order(ByteOrder.LITTLE_ENDIAN)
}

private const val FLOAT = 3

/** What a file says about itself before its sound is never this long. */
private const val MOST_ABOUT = 1_000_000

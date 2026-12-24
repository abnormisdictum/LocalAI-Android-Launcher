package launcher.backend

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

/** The first channel of a 16-bit or 32-bit float WAV file. */
internal fun decodeWav(file: ByteArray): Sound {
    val bytes = ByteBuffer.wrap(file).order(ByteOrder.LITTLE_ENDIAN)
    if (file.size < 12 || String(file, 0, 4) != "RIFF" || String(file, 8, 4) != "WAVE") throw Problem("The server's voice sent a kind of sound the app can't play.")
    bytes.position(12)
    var format = Format(1, 1, 16_000, 16)
    while (bytes.remaining() >= 8) {
        val name = String(ByteArray(4).also(bytes::get))
        val size = chunkSize(bytes.int, bytes.remaining())
        val chunk = bytes.slice().order(ByteOrder.LITTLE_ENDIAN).also { it.limit(size) }
        if (name == "fmt ") format = readFormat(chunk)
        if (name == "data") return Sound(readSamples(chunk, format), format.rate)
        bytes.position(minOf(bytes.position() + size + size % 2, bytes.limit()))
    }
    throw Problem("The server's voice sent no sound.")
}

private class Format(val kind: Int, val channels: Int, val rate: Int, val bits: Int)

/** A file that was streamed leaves the size unknown (0 or all ones): then the chunk runs to the end. */
private fun chunkSize(said: Int, left: Int) = if (said <= 0 || said > left) left else said

private fun readFormat(chunk: ByteBuffer) = Format(chunk.getShort(0).toInt(), chunk.getShort(2).toInt().coerceAtLeast(1), chunk.getInt(4), chunk.getShort(14).toInt())

private fun readSamples(data: ByteBuffer, format: Format): FloatArray = when {
    format.kind != FLOAT && format.bits == 16 -> FloatArray(data.remaining() / 2 / format.channels) { data.getShort(it * 2 * format.channels) / 32768f }
    format.kind == FLOAT && format.bits == 32 -> FloatArray(data.remaining() / 4 / format.channels) { data.getFloat(it * 4 * format.channels) }
    else -> throw Problem("The server's voice sent a kind of sound the app can't play.")
}

private const val FLOAT = 3

package launcher.engine

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.KeywordSpotter
import com.k2fsa.sherpa.onnx.KeywordSpotterConfig
import com.k2fsa.sherpa.onnx.OnlineModelConfig
import com.k2fsa.sherpa.onnx.OnlineStream
import com.k2fsa.sherpa.onnx.OnlineTransducerModelConfig
import java.text.Normalizer
import launcher.contracts.Problem

/** Hears the words that wake the launcher, with a small model that is packed into the app. Any English words will do. */
class WakeWord(assets: AssetManager) : AutoCloseable {
    private val spotter = KeywordSpotter(assets, spotting("wake"))
    private val pieces = assets.open("wake/tokens.txt").bufferedReader().useLines(::pieces)
    private var stream: OnlineStream? = null

    /** Forgets what it heard before, and waits for [words]. */
    fun start(words: String) {
        stream?.release()
        stream = spotter.createStream(spell(words, pieces))
    }

    /** Adds [sound], 16 kHz; true once the words were said. */
    fun hears(sound: FloatArray): Boolean {
        val stream = stream ?: return false
        stream.acceptWaveform(sound, RATE)
        var heard = false
        while (spotter.isReady(stream)) {
            spotter.decode(stream)
            if (spotter.getResult(stream).keyword.isNotEmpty()) heard = true
        }
        return heard
    }

    override fun close() {
        stream?.release()
        spotter.release()
    }

    private companion object {
        const val RATE = 16_000
    }
}

/** How the model in [folder] listens. It wants some words from the start: "none.txt" has some that nobody says. */
internal fun spotting(folder: String) = KeywordSpotterConfig(
    modelConfig = OnlineModelConfig(transducer = OnlineTransducerModelConfig("$folder/encoder.onnx", "$folder/decoder.onnx", "$folder/joiner.onnx"), tokens = "$folder/tokens.txt", numThreads = 1),
    keywordsFile = "$folder/none.txt", keywordsScore = 2f, keywordsThreshold = 0.1f, numTrailingBlanks = 1,
)

/** The pieces of words that the model knows, from the [lines] of its list. */
internal fun pieces(lines: Sequence<String>): Set<String> = lines.map { it.substringBeforeLast(' ') }.toSet()

/** [words] in the model's [pieces], each as long as can be: "Hey Luna" is "▁HE Y ▁ LU N A". */
internal fun spell(words: String, pieces: Set<String>): String {
    val plain = Normalizer.normalize(words, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").uppercase()
    var rest = plain.trim().split(Regex("\\s+")).joinToString("") { "▁$it" }
    val spelled = mutableListOf<String>()
    while (rest.isNotEmpty()) {
        val piece = (rest.length downTo 1).map(rest::take).find { it in pieces } ?: throw Problem("The wake word can only have the letters A to Z.")
        spelled += piece
        rest = rest.drop(piece.length)
    }
    return spelled.joinToString(" ")
}

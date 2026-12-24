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
class WakeWord(private val assets: AssetManager) : AutoCloseable {
    private val spotter = KeywordSpotter(assets, spotting("wake"))
    private var stream: OnlineStream? = null

    /** Forgets what it heard before, and waits for [words]. */
    fun start(words: String) {
        stream?.release()
        stream = spotter.createStream(sounds(words))
    }

    private fun sounds(words: String): String {
        val plain = plain(words)
        return spell(plain, assets.open("wake/en.phone").bufferedReader().useLines { said(plain, it) })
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
    keywordsFile = "$folder/none.txt", maxActivePaths = 24, keywordsScore = 2f, keywordsThreshold = 0.1f, numTrailingBlanks = 1,
)

/** [words] in capitals, without accents. */
internal fun plain(words: String): String = Normalizer.normalize(words, Normalizer.Form.NFD).replace(Regex("\\p{M}"), "").uppercase().trim()

/** How each word that is part of [words] is said, from the [lines] of the model's dictionary, such as "LUNA L UW1 N AH0". */
internal fun said(words: String, lines: Sequence<String>): Map<String, String> =
    lines.map { it.substringBefore(' ') to it.substringAfter(' ') }.filter { (word, _) -> word in words }.toMap()

/** The sounds of [words]. A word that isn't in the dictionary is made of [said] parts, each as long as can be: "LUNABEE" is "LUNA" and "BEE". */
internal fun spell(words: String, said: Map<String, String>): String = words.split(Regex("\\s+")).joinToString(" ") { word ->
    var rest = word
    val sounds = mutableListOf<String>()
    while (rest.isNotEmpty()) {
        val part = (rest.length downTo 1).map(rest::take).find { it in said } ?: throw Problem("The wake word can only have the letters A to Z.")
        sounds += said.getValue(part)
        rest = rest.drop(part.length)
    }
    sounds.joinToString(" ")
}

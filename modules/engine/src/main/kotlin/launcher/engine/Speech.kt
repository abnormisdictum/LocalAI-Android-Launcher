package launcher.engine

import com.k2fsa.sherpa.onnx.OfflineModelConfig
import com.k2fsa.sherpa.onnx.OfflineMoonshineModelConfig
import com.k2fsa.sherpa.onnx.OfflineRecognizer
import com.k2fsa.sherpa.onnx.OfflineRecognizerConfig
import com.k2fsa.sherpa.onnx.OfflineTts
import com.k2fsa.sherpa.onnx.OfflineTtsConfig
import com.k2fsa.sherpa.onnx.OfflineTtsModelConfig
import com.k2fsa.sherpa.onnx.OfflineTtsSupertonicModelConfig
import com.k2fsa.sherpa.onnx.OfflineWhisperModelConfig
import java.io.File
import launcher.contracts.Heard
import launcher.contracts.Sound

/** Turns speech into text with the model in [folder]. */
internal class Ears(folder: File) {
    private val recognizer = OfflineRecognizer(null, OfflineRecognizerConfig(modelConfig = hearing(folder)))

    fun hear(samples: FloatArray, rate: Int): Heard {
        val stream = recognizer.createStream()
        try {
            stream.acceptWaveform(samples, rate)
            recognizer.decode(stream)
            return recognizer.getResult(stream).let { Heard(it.text.trim(), it.lang.trim('<', '|', '>')) }
        } finally {
            stream.release()
        }
    }
}

/** Turns text into speech with the voice in [folder]. */
internal class Mouth(folder: File) {
    private val voice = OfflineTts(null, OfflineTtsConfig(model = speaking(folder)))

    fun speak(text: String): Sound = voice.generate(text, 0, 1f).let { Sound(it.samples, it.sampleRate) }
}

/** What kind of speech model is in [folder] shows in its files' names. */
internal fun hearing(folder: File): OfflineModelConfig {
    val find = Finder(folder)
    val config = OfflineModelConfig(tokens = find("tokens.txt"), numThreads = THREADS)
    return when {
        find.has("preprocess") -> config.copy(moonshine = OfflineMoonshineModelConfig(preprocessor = find("preprocess"), encoder = find("encode"), uncachedDecoder = find("uncached_decode"), cachedDecoder = find("cached_decode")))
        find.has("decoder_model_merged") -> config.copy(moonshine = OfflineMoonshineModelConfig(encoder = find("encoder_model"), mergedDecoder = find("decoder_model_merged")))
        else -> config.copy(whisper = OfflineWhisperModelConfig(encoder = find("encoder"), decoder = find("decoder")))
    }
}

/** The voices are Supertonic's: they need no list of how each word sounds, and speak several languages. */
internal fun speaking(folder: File): OfflineTtsModelConfig {
    val find = Finder(folder)
    val voice = OfflineTtsSupertonicModelConfig(
        durationPredictor = find("duration_predictor"), textEncoder = find("text_encoder"), vectorEstimator = find("vector_estimator"),
        vocoder = find("vocoder"), ttsJson = find("tts.json"), unicodeIndexer = find("unicode_indexer"), voiceStyle = find("voice.bin"),
    )
    return OfflineTtsModelConfig(supertonic = voice, numThreads = THREADS)
}

/** Finds a model's files by a part of their names: one that starts with it before one that only has it. */
private class Finder(private val folder: File) {
    private val names = folder.list().orEmpty().sorted()

    private fun name(part: String) = names.find { it.startsWith(part) } ?: names.find { it.endsWith(part) } ?: names.find { part in it }

    fun has(part: String) = name(part) != null

    operator fun invoke(part: String): String = File(folder, name(part) ?: throw IllegalStateException("The model is missing its file “$part”.")).path
}

private const val THREADS = 4

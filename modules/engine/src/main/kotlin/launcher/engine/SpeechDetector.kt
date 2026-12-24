package launcher.engine

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/** Hears whether someone is speaking, with a small model that is packed into the app. */
class SpeechDetector(assets: AssetManager) : AutoCloseable {
    private val vad = Vad(assets, VadModelConfig(sileroVadModelConfig = SileroVadModelConfig(MODEL, minSilenceDuration = SILENCE_S, maxSpeechDuration = LONGEST_S)))

    /** Forgets what it heard before, to start afresh. */
    fun start() {
        vad.clear()
        vad.reset()
    }

    /** Adds [sound], 16 kHz; true while someone is speaking, and for [SILENCE_S] after. */
    fun hears(sound: FloatArray): Boolean {
        vad.acceptWaveform(sound)
        vad.clear() // it keeps the speech too, which nobody here needs
        return vad.isSpeechDetected()
    }

    override fun close() = vad.release()

    companion object {
        /** So long a silence isn't just the space between two words. */
        const val SILENCE_S = 0.4f
        private const val MODEL = "silero_vad.onnx"
        private const val LONGEST_S = 30f
    }
}

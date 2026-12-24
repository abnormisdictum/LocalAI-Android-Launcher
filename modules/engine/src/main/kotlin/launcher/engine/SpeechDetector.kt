package launcher.engine

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig

/** Hears when someone speaks and when they stop, with a small model that is packed into the app. */
class SpeechDetector(assets: AssetManager) : AutoCloseable {
    private val vad = Vad(assets, VadModelConfig(sileroVadModelConfig = SileroVadModelConfig(MODEL, minSilenceDuration = PAUSE_S, maxSpeechDuration = LONGEST_S)))

    /** True while someone is speaking. */
    val speaking: Boolean get() = vad.isSpeechDetected()

    /** Forgets what it heard before, to start afresh. */
    fun start() {
        vad.clear()
        vad.reset()
    }

    /** Adds [sound], 16 kHz; gives what was said once a pause follows it, otherwise null. */
    fun add(sound: FloatArray): FloatArray? {
        vad.acceptWaveform(sound)
        return take()
    }

    /** What was said so far, when listening ends before a pause; null when nobody spoke. */
    fun finish(): FloatArray? {
        vad.flush()
        return take()
    }

    private fun take(): FloatArray? = if (vad.empty()) null else vad.front().samples.also { vad.clear() }

    override fun close() = vad.release()

    private companion object {
        const val MODEL = "silero_vad.onnx"
        const val PAUSE_S = 0.9f
        const val LONGEST_S = 30f
    }
}

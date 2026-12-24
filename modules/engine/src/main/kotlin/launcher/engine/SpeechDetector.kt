package launcher.engine

import android.content.res.AssetManager
import com.k2fsa.sherpa.onnx.SileroVadModelConfig
import com.k2fsa.sherpa.onnx.Vad
import com.k2fsa.sherpa.onnx.VadModelConfig
import launcher.contracts.Pause

/** Hears when someone speaks and when they stop, with a small model that is packed into the app. */
class SpeechDetector(private val assets: AssetManager) : AutoCloseable {
    private var pause = Pause.NORMAL
    private var vad = detector()

    private fun detector() = Vad(assets, VadModelConfig(sileroVadModelConfig = SileroVadModelConfig(MODEL, minSilenceDuration = pause.seconds, maxSpeechDuration = LONGEST_S)))

    /** True while someone is speaking. */
    val speaking: Boolean get() = vad.isSpeechDetected()

    /** Forgets what it heard before, to start afresh. Someone who is silent for [wanted] has finished. */
    fun start(wanted: Pause) {
        if (wanted != pause) {
            pause = wanted
            vad.release()
            vad = detector()
        }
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
        const val LONGEST_S = 30f
    }
}

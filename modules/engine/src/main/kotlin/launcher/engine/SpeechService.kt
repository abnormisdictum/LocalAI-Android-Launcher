package launcher.engine

import android.app.Service
import android.content.Intent
import android.os.IBinder
import android.os.Process
import android.os.SharedMemory
import java.io.File

/** Keeps a speech model and a voice in memory while the launcher holds on to this service. */
class SpeechService : Service() {
    private var ears: Pair<String, Ears>? = null
    private var mouth: Pair<String, Mouth>? = null

    private val binder = object : ISpeech.Stub() {
        override fun hear(folder: String, sound: SharedMemory, rate: Int, language: Array<String>): String {
            val heard = ears(folder).hear(sound.use(::samplesIn), rate)
            language[0] = heard.language
            return heard.text
        }

        override fun speak(folder: String, text: String, rate: IntArray): SharedMemory {
            val sound = mouth(folder).speak(text)
            rate[0] = sound.rate
            return shared(sound.samples)
        }
    }

    @Synchronized private fun ears(folder: String) = ears?.takeIf { it.first == folder }?.second ?: Ears(File(folder)).also { ears = folder to it }

    @Synchronized private fun mouth(folder: String) = mouth?.takeIf { it.first == folder }?.second ?: Mouth(File(folder)).also { mouth = folder to it }

    override fun onBind(intent: Intent): IBinder = binder

    /** Ends the process too, so that the models' memory is free at once. */
    override fun onDestroy() = Process.killProcess(Process.myPid())
}

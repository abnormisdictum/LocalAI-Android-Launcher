package launcher.app

import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import launcher.communication.sentences
import launcher.contracts.Access
import launcher.contracts.Problem
import launcher.contracts.Sound
import launcher.contracts.Use
import launcher.sound.SoundBox
import launcher.sound.loudness

/** Listens and speaks, by passing sound between the modules for sound, speech and routing. */
class Voice(private val modules: Modules, private val phone: Phone) {
    @Volatile private var done = false

    /** Hears one thing said, until a pause, and gives it as text; null when nothing was said. */
    suspend fun listen(): String? {
        if (!phone.allow(Access.MICROPHONE)) throw Problem("The launcher can't hear you until you allow the microphone.")
        val speech = try {
            show(listening = true)
            record()
        } finally {
            show(listening = false)
        }
        return speech?.let { understand(it) }
    }

    /** Ends listening now, with what was said so far. */
    fun finish() {
        done = true
    }

    /** Reads [text] aloud, sentence by sentence: the next is made while one is heard. */
    suspend fun say(text: String) {
        val speech = flow { sentences(text).forEach { sentence -> emit(modules.router.use { router -> router.ask(Use.SPEAK) { it.speak(sentence) } }) } }
        modules.sound.use { it.play(speech.buffer(1)) }
    }

    private suspend fun record(): FloatArray? = modules.engine.use { detector ->
        done = false
        detector.start()
        var said: FloatArray? = null
        var pieces = 0
        modules.sound.use { sound ->
            sound.microphone().takeWhile { piece ->
                show(listening = true, loudness(piece))
                said = detector.add(piece)
                pieces++
                said == null && !done && (detector.speaking || pieces < MOST_SILENT_PIECES)
            }.collect()
        }
        said ?: detector.finish()
    }

    private suspend fun understand(speech: FloatArray): String? =
        modules.router.use { router -> router.ask(Use.HEAR) { it.hear(Sound(speech, SoundBox.RATE)) } }.text.ifBlank { null }

    private fun show(listening: Boolean, loudness: Float = 0f) = modules.communication.use { talk -> talk.show { it.copy(listening = listening, loudness = loudness) } }

    private companion object {
        /** Eight seconds without a word: the person isn't going to say anything. */
        const val MOST_SILENT_PIECES = 80
    }
}

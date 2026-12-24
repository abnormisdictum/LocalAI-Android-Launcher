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
import launcher.engine.SpeechDetector
import launcher.sound.Leveller
import launcher.sound.SoundBox
import launcher.sound.loudness

/** Listens and speaks, by passing sound between the modules for sound, speech and routing. */
class Voice(private val modules: Modules, private val phone: Phone) {
    @Volatile private var done = false

    /** Hears one thing said, until a pause, and gives it as text; null when nothing was said. */
    suspend fun listen(): String? {
        if (!phone.allow(Access.MICROPHONE)) throw Problem("The launcher can't hear you until you allow the microphone.")
        return record()?.let { understand(it) }
    }

    /** Waits for the wake word [words], calls [heard], and gives what is said next, in the same breath or after a pause. */
    suspend fun listenAfter(words: String, heard: () -> Unit): FloatArray? = modules.wakeWord.use { ear ->
        ear.start(words)
        val leveller = Leveller()
        record { piece -> ear.hears(leveller.level(piece)).also { if (it) heard() } }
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

    /** Records what is said once [begins] is true of a piece of sound: at once, unless there is something to wait for. */
    private suspend fun record(begins: (FloatArray) -> Boolean = { true }): FloatArray? = modules.engine.use { detector ->
        detector.start(modules.settings.use { it.read() }.pause)
        done = false
        var before = emptyList<FloatArray>()
        var take: Take? = null
        try {
            modules.sound.use { sound ->
                sound.microphone().takeWhile { piece ->
                    val now = take ?: if (begins(piece)) Take(detector).also { new -> take = new; before.forEach(new::add) } else null
                    before = (before + piece).takeLast(LATE_PIECES)
                    now?.add(piece) ?: true
                }.collect()
            }
        } finally {
            show(listening = false)
        }
        take?.end()
    }

    /** One recording. */
    private inner class Take(private val detector: SpeechDetector) {
        private var said: FloatArray? = null
        private var pieces = 0

        /** Adds [piece]; false when everything was said. */
        fun add(piece: FloatArray): Boolean {
            show(listening = true, loudness(piece))
            said = detector.add(piece)
            pieces++
            return said == null && !done && (detector.speaking || pieces < MOST_SILENT_PIECES)
        }

        fun end(): FloatArray? = said ?: detector.finish()
    }

    suspend fun understand(speech: FloatArray): String? =
        modules.router.use { router -> router.ask(Use.HEAR) { it.hear(Sound(speech, SoundBox.RATE)) } }.text.ifBlank { null }

    private fun show(listening: Boolean, loudness: Float = 0f) = modules.communication.use { talk -> talk.show { it.copy(listening = listening, loudness = loudness) } }

    private companion object {
        /** Eight seconds without a word: the person isn't going to say anything. */
        const val MOST_SILENT_PIECES = 80

        /** The wake word is noticed a little late, when the next words may have begun: that much sound is kept for them. */
        const val LATE_PIECES = 1
    }
}

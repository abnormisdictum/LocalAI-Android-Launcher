package launcher.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.flow.buffer
import kotlinx.coroutines.flow.collect
import kotlinx.coroutines.flow.flow
import kotlinx.coroutines.flow.takeWhile
import launcher.communication.sentences
import launcher.contracts.Access
import launcher.contracts.Problem
import launcher.contracts.Sound
import launcher.contracts.Use
import launcher.sound.Leveller
import launcher.sound.SoundBox
import launcher.sound.loudness

/** Listens and speaks, by passing sound between the modules for sound, speech and routing. Speech becomes text in [scope], once the models are [ready]. */
class Voice(private val modules: Modules, private val phone: Phone, private val scope: CoroutineScope, private val ready: suspend () -> Unit) {
    @Volatile private var done = false

    /** Hears one thing said, until a pause, and gives it as text; null when nothing was said. */
    suspend fun listen(): String? {
        if (!phone.allow(Access.MICROPHONE)) throw Problem("The launcher can't hear you until you allow the microphone.")
        return record()?.let { text(it) }
    }

    /** Waits for the wake word [words], calls [heard], and gives what is said next, in the same breath or after a pause: see [text]. */
    suspend fun listenAfter(words: String, heard: () -> Unit): Deferred<String?>? = modules.wakeWord.use { ear ->
        ear.start(words)
        val leveller = Leveller()
        record { piece -> ear.hears(leveller.level(piece)).also { if (it) heard() } }
    }

    /** Waits for the text that is [coming]. Who stops waiting doesn't want it any more. */
    suspend fun text(coming: Deferred<String?>): String? = try { coming.await() } finally { coming.cancel() }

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
    private suspend fun record(begins: (FloatArray) -> Boolean = { true }): Deferred<String?>? = modules.engine.use { detector ->
        val pause = modules.settings.use { it.read() }.pause
        detector.start()
        done = false
        var before = emptyList<FloatArray>()
        var take: Take? = null
        fun add(piece: FloatArray, to: Take): Boolean {
            show(listening = true, loudness(piece))
            return to.add(piece, detector.hears(piece)) && !done
        }
        try {
            modules.sound.use { sound ->
                sound.microphone().takeWhile { piece ->
                    val now = take ?: if (begins(piece)) Take(pause, scope, ::understand).also { new -> take = new; before.forEach { add(it, new) } } else null
                    before = (before + piece).takeLast(LATE_PIECES)
                    now?.let { add(piece, it) } ?: true
                }.collect()
            }
        } catch (ended: Throwable) {
            take?.drop()
            throw ended
        } finally {
            show(listening = false)
        }
        take?.end()
    }

    private suspend fun understand(speech: FloatArray): String? {
        ready()
        return modules.router.use { router -> router.ask(Use.HEAR) { it.hear(Sound(speech, SoundBox.RATE)) } }.text.ifBlank { null }
    }

    private fun show(listening: Boolean, loudness: Float = 0f) = modules.communication.use { talk -> talk.show { it.copy(listening = listening, loudness = loudness) } }

    private companion object {
        /** The wake word is noticed a little late, when the next words may have begun: that much sound is kept for them. */
        const val LATE_PIECES = 1
    }
}

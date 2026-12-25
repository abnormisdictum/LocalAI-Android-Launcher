package launcher.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.async
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.consumeAsFlow
import launcher.communication.sentences
import launcher.contracts.Problem

/** Reads an answer aloud with [say] while it is still being written: each sentence as soon as it is complete. */
class Reader(private val scope: CoroutineScope, private val say: suspend (Flow<String>) -> Unit) {
    private var waiting = Channel<String>(Channel.UNLIMITED)
    private var speech: Deferred<Unit>? = null
    private var given = 0

    /** What went wrong with the voice. It doesn't stop the answer, and nothing more is read. */
    var problem: Problem? = null
        private set

    /** Takes [text], the answer as far as it is written: its last sentence may still go on. */
    fun read(text: String) = give(sentences(text).dropLast(1))

    /** Takes the whole [text], and returns when all of it was heard. */
    suspend fun finish(text: String) {
        give(sentences(text))
        waiting.close()
        try { speech?.await() } catch (wrong: Problem) { problem = wrong }
        waiting = Channel(Channel.UNLIMITED)
        speech = null
        startOver()
    }

    /** The next text is a new one, not a longer one. */
    fun startOver() {
        given = 0
    }

    private fun give(sentences: List<String>) {
        if (problem != null) return
        sentences.drop(given).forEach { waiting.trySend(it) }
        given = maxOf(given, sentences.size)
        if (given > 0 && speech == null) speech = waiting.let { words -> scope.async { say(words.consumeAsFlow()) } }
    }
}

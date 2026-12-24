package launcher.app

import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.launch
import launcher.communication.question
import launcher.contracts.Action
import launcher.contracts.Card
import launcher.contracts.Problem

/** Gets the person's answer to a question: by a tap, or by voice when they are talking. The first answer counts, and silence is never a yes. */
class Consent(private val modules: Modules, private val voice: Voice) {

    suspend fun agrees(action: Action, aloud: Boolean): Boolean {
        val card = question(action)
        val words = card.details.joinToString(" ", card.title + " ") { (_, value) -> value }
        return hearing(if (aloud) "$words Say yes or no." else null) { modules.communication.use { it.confirm(card) } }
    }

    suspend fun choose(title: String, options: List<String>, aloud: Boolean): Int? =
        hearing(if (aloud) title + options.withIndex().joinToString(" ", " ") { "${it.index + 1}: ${it.value}." } else null) { modules.communication.use { it.choose(Card.Choose(title, options)) } }

    /** Listens once for the answer to the question on the screen; false when it was not understood. */
    suspend fun listen(): Boolean = voice.listen()?.let { heard -> modules.communication.use { it.hear(heard) } } ?: false

    /** Waits for [answer] while asking [question] aloud, when there is one. */
    private suspend fun <T> hearing(question: String?, answer: suspend () -> T): T = coroutineScope {
        val ear = question?.let { launch { askAloud(it) } }
        try {
            answer()
        } finally {
            ear?.cancel()
        }
    }

    /** It listens only after it has stopped speaking, so its own voice can't agree to anything. */
    private suspend fun askAloud(question: String) {
        try {
            voice.say(question)
            repeat(MOST_TRIES) {
                if (listen()) return
                voice.say("Please say yes or no, or tap.")
            }
        } catch (_: Problem) {
            // The question is still on the screen, so a tap answers it.
        }
    }

    private companion object {
        const val MOST_TRIES = 3
    }
}

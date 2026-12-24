package launcher.communication

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import launcher.contracts.Card
import launcher.contracts.View

/**
 * Talks with the person: it prepares [view], which is all there is to draw, and takes their answers.
 * A question can be answered by voice or by a tap, and the first answer counts.
 */
class Communication(private val view: MutableStateFlow<View>) {
    @Volatile private var waiting: CompletableDeferred<Int>? = null

    fun show(change: (View) -> View) = view.update(change)

    /** Shows [card] and waits for the yes or no. */
    suspend fun confirm(card: Card.Confirm): Boolean = ask(card) == YES

    /** Shows [card] and waits for the choice: its index, or null when it was dropped. */
    suspend fun choose(card: Card.Choose): Int? = ask(card).takeIf(card.options.indices::contains)

    fun answer(yes: Boolean) = pick(if (yes) YES else DROPPED)

    fun pick(index: Int) {
        waiting?.complete(index)
    }

    /** Takes what was [heard] as the answer to the card on the screen; false when it isn't clear. */
    fun hear(heard: String): Boolean {
        val answer = when (val card = view.value.card) {
            is Card.Confirm -> when (yesOrNo(heard)) { Said.YES -> YES; Said.NO -> DROPPED; Said.UNCLEAR -> null }
            is Card.Choose -> whichOne(heard, card.options) ?: DROPPED.takeIf { yesOrNo(heard) == Said.NO }
            null -> null
        }
        answer?.let(::pick)
        return answer != null
    }

    private suspend fun ask(card: Card): Int {
        val answer = CompletableDeferred<Int>()
        waiting = answer
        show { it.copy(card = card) }
        try {
            return answer.await()
        } finally {
            waiting = null
            show { it.copy(card = null) }
        }
    }

    private companion object {
        const val YES = 0
        const val DROPPED = -1
    }
}

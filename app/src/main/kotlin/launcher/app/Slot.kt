package launcher.app

import kotlin.coroutines.cancellation.CancellationException
import launcher.contracts.Problem
import launcher.contracts.Refused

/**
 * Holds one module and keeps its faults away from the rest. After a fault the module is made afresh
 * the next time it is used, three times at most; then it stays off until the person tries again.
 */
class Slot<M : Any>(val name: String, private val onChange: () -> Unit, private val note: (String, Throwable) -> Unit, internal var make: () -> M) {
    private var module: M? = null
    private var faults = 0

    val broken get() = faults > MOST_RESTARTS

    /** Has the module do [job]. Whatever goes wrong comes out as a [Problem], in words for the person. */
    inline fun <T> use(job: (M) -> T): T = try {
        job(running()).also { worked() }
    } catch (fault: Throwable) {
        throw seen(fault)
    }

    /** Lets a module that is off start again. */
    @Synchronized fun tryAgain() {
        faults = 0
        onChange()
    }

    @PublishedApi @Synchronized internal fun running(): M {
        if (broken) throw Problem("“$name” is off after it stopped working.")
        return module ?: make().also { module = it }
    }

    @PublishedApi @Synchronized internal fun worked() {
        if (!broken) faults = 0
    }

    /** What to throw for [fault]: what can happen in normal use passes through, anything else counts against the module. */
    @PublishedApi @Synchronized internal fun seen(fault: Throwable): Throwable {
        if (fault is Problem || fault is Refused || fault is CancellationException) return fault
        module = null
        faults++
        note("$name stopped working", fault)
        if (broken) onChange()
        return Problem("“$name” stopped working. Please try again.", cause = fault)
    }

    private companion object {
        const val MOST_RESTARTS = 3
    }
}

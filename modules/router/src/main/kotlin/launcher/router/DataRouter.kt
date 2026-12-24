package launcher.router

import java.util.concurrent.ConcurrentHashMap
import launcher.contracts.Mind
import launcher.contracts.PhoneUse
import launcher.contracts.Problem
import launcher.contracts.Use

/**
 * Chooses who answers each request: the server, or the engines on the phone, as the person set with
 * [choice] for each use. [phone] gives null while there is no model for that use on the phone.
 */
class DataRouter(private val server: Mind, private val phone: (Use) -> Mind?, private val choice: (Use) -> PhoneUse) {
    private val awayAt = ConcurrentHashMap<Use, Long>()

    suspend fun <T> ask(use: Use, request: suspend (Mind) -> T): T {
        val helper = if (choice(use) == PhoneUse.NEVER) null else phone(use)
        if (helper != null && (choice(use) == PhoneUse.ALWAYS || wasAway(use))) return request(helper)
        return try {
            request(server)
        } catch (away: Problem) {
            if (!away.unreachable || helper == null) throw away
            awayAt[use] = System.nanoTime()
            request(helper)
        }
    }

    /** Whether the server was away just now: trying it again every time would make the person wait every time. */
    private fun wasAway(use: Use) = awayAt[use].let { it != null && System.nanoTime() - it < PAUSE_NS }

    private companion object {
        const val PAUSE_NS = 60_000_000_000
    }
}

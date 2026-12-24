package launcher.router

import launcher.contracts.Mind
import launcher.contracts.Problem

/**
 * Chooses who answers each request: the server, or the engines on the phone when the server can't be
 * reached. [phone] gives null while no models are on the phone.
 */
class DataRouter(private val server: Mind, private val phone: () -> Mind?) {

    suspend fun <T> ask(request: suspend (Mind) -> T): T = try {
        request(server)
    } catch (away: Problem) {
        if (!away.unreachable) throw away
        request(phone() ?: throw away)
    }
}

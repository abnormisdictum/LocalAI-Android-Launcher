package launcher.downloads

import java.util.concurrent.ConcurrentHashMap
import kotlin.coroutines.cancellation.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.job
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import launcher.contracts.Download
import launcher.contracts.Offer
import launcher.contracts.Problem

/** The download manager: everything that is downloaded waits here for its turn. [change] changes the list that the person sees. */
class Downloads(private val change: ((List<Download>) -> List<Download>) -> Unit) {
    private val jobs = ConcurrentHashMap<String, Job>()

    /** Lets one in at a time, in the order they came. */
    private val turn = Mutex()

    /** Has [work] bring [offer] when its turn comes. What goes wrong stays in the list, and the next one goes on. What is in the list already isn't added again. */
    suspend fun bring(offer: Offer, work: suspend (onBytes: (Long, Long) -> Unit) -> Unit) {
        if (jobs.putIfAbsent(offer.id, currentCoroutineContext().job) != null) return
        try {
            change { list -> list.filter { it.offer.id != offer.id } + Download(offer) }
            turn.withLock {
                update(offer) { it.copy(started = true) }
                work { bytes, whole -> update(offer) { it.copy(bytes = bytes, whole = whole) } }
            }
            forget(offer)
        } catch (problem: Problem) {
            update(offer) { it.copy(problem = problem.message) }
        } catch (stopped: CancellationException) {
            forget(offer)
            throw stopped
        } finally {
            jobs.remove(offer.id)
        }
    }

    /** Stops [offer], or takes it off the list when it went wrong. */
    fun stop(offer: Offer) = jobs[offer.id]?.cancel() ?: forget(offer)

    private fun forget(offer: Offer) = change { list -> list.filter { it.offer.id != offer.id } }

    private fun update(offer: Offer, how: (Download) -> Download) = change { list -> list.map { if (it.offer.id == offer.id) how(it) else it } }
}

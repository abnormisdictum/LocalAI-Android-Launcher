package launcher.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.withContext
import launcher.contracts.Offer
import launcher.contracts.PhoneUse
import launcher.contracts.Problem
import launcher.contracts.Use
import launcher.contracts.Offline
import launcher.models.OFFERS

/** Brings models to the phone when the person asks for them, and only then: the download manager says whose turn it is, the connection manager downloads, the store checks and keeps. */
class ModelKeeper(private val modules: Modules, private val phone: Phone) {

    /** Shows what is on the phone, and what can be had. */
    suspend fun look() {
        show { shown -> modules.store.use { shown.copy(kept = it.kept(), free = it.free, offers = OFFERS) } }
        val server = modules.settings.use { it.read() }.server ?: return
        val files = try { modules.library.use { it.modelFiles(server) } } catch (_: Problem) { emptyList() }
        show { it.copy(onServer = files) }
    }

    suspend fun fetch(offer: Offer) = bring(offer) { onBytes ->
        if (phone.metered && !modules.settings.use { it.read() }.anyNetwork) throw Problem("There is no Wi-Fi now. You can allow downloads over mobile data on this page.")
        val part = modules.store.use { it.partOf(offer.link) }
        val print = patiently(offer) { modules.connection.use { it.fetch(offer.link, part, offer.print, onBytes) } }
        modules.store.use { it.keep(part, offer.name, print) }
    }

    /** Has [work] go on after a lost connection, a few times. Without a fingerprint it would start from the beginning, so that is left to the person. */
    private suspend fun patiently(offer: Offer, work: suspend () -> String): String {
        repeat(if (offer.print.isEmpty()) 0 else MOST_LOSSES) {
            try { return work() } catch (lost: Problem) { if (!lost.unreachable) throw lost }
            delay(REST_MS)
        }
        return work()
    }

    /** What the person asked for before the launcher was stopped. */
    fun unfinished(): List<Offer> = modules.downloads.use { it.unfinished() }

    fun stop(offer: Offer) = modules.downloads.use { it.stop(offer) }

    /** Takes in a file that the person picks on the phone. */
    suspend fun pick() {
        val file = phone.pickFile() ?: return
        bring(Offer(file.name, "")) { modules.store.use { store -> store.keep(file.open().use(store::copy), file.name, "") } }
    }

    suspend fun drop(use: Use) {
        withContext(Dispatchers.IO) { modules.store.use { it.remove(use) } }
        look()
    }

    /** Has [work] done when its turn comes, and then shows the new model. */
    private suspend fun bring(offer: Offer, work: suspend (onBytes: (Long, Long) -> Unit) -> Use) = modules.downloads.use { downloads ->
        downloads.bring(offer) { onBytes ->
            val use = withContext(Dispatchers.IO) { work(onBytes) }
            ready(offer.name, use)
        }
    }

    private suspend fun ready(name: String, use: Use) {
        look()
        if (modules.settings.use { it.read() }.phoneUse[use] == PhoneUse.NEVER) modules.communication.use { talk -> talk.show { it.copy(notice = "$name is ready. To use it, choose “This phone” in Settings, Models and voice.") } }
    }

    private fun show(change: (Offline) -> Offline) = modules.communication.use { talk -> talk.show { it.copy(offline = change(it.offline)) } }

    private companion object {
        const val MOST_LOSSES = 5
        const val REST_MS = 10_000L
    }
}

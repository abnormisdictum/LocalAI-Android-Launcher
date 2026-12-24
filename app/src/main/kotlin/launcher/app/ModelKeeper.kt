package launcher.app

import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import launcher.contracts.Arriving
import launcher.contracts.Offer
import launcher.contracts.PhoneUse
import launcher.contracts.Problem
import launcher.contracts.Use
import launcher.contracts.Offline
import launcher.models.OFFERS

/** Brings models to the phone when the person asks for them, and only then: the connection manager downloads, the store checks and keeps. */
class ModelKeeper(private val modules: Modules, private val phone: Phone) {

    /** Shows what is on the phone, and what can be had. */
    suspend fun look() {
        show { shown -> modules.store.use { shown.copy(kept = it.kept(), free = it.free, offers = OFFERS) } }
        val server = modules.settings.use { it.read() }.server ?: return
        val files = try { modules.library.use { it.modelFiles(server) } } catch (_: Problem) { emptyList() }
        show { it.copy(onServer = files) }
    }

    suspend fun fetch(offer: Offer) {
        if (phone.metered && !modules.settings.use { it.read() }.anyNetwork) throw Problem("There is no Wi-Fi now. You can allow downloads over mobile data on this page.")
        arriving(offer.name) {
            val part = modules.store.use { it.partOf(offer.link) }
            val print = modules.connection.use { it.fetch(offer.link, part, offer.print) { bytes, whole -> show { shown -> shown.copy(arriving = Arriving(offer.name, bytes, whole)) } } }
            modules.store.use { it.keep(part, offer.name, print) }
        }
    }

    /** Takes in a file that the person picks on the phone. */
    suspend fun pick() {
        val file = phone.pickFile() ?: return
        arriving(file.name) { modules.store.use { store -> store.keep(file.open().use(store::copy), file.name, "") } }
    }

    suspend fun drop(use: Use) {
        withContext(Dispatchers.IO) { modules.store.use { it.remove(use) } }
        look()
    }

    private suspend fun arriving(name: String, work: suspend () -> Unit) {
        try {
            show { it.copy(arriving = Arriving(name)) }
            withContext(Dispatchers.IO) { work() }
        } finally {
            show { it.copy(arriving = null) }
        }
        look()
        if (modules.settings.use { it.read() }.phoneUse == PhoneUse.NEVER) modules.communication.use { talk -> talk.show { it.copy(notice = "$name is ready. Now choose when the phone may answer.") } }
    }

    private fun show(change: (Offline) -> Offline) = modules.communication.use { talk -> talk.show { it.copy(offline = change(it.offline)) } }
}

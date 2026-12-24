package launcher.app

import launcher.contracts.PlacedWidget
import launcher.contracts.WidgetOffer

/** Puts widgets on the home screen and takes them off. */
class WidgetKeeper(private val modules: Modules, private val phone: Phone, private val upkeep: Upkeep) {

    /** Places [offer] below the others; false when the person says no to Android or to the widget's app. */
    suspend fun add(offer: WidgetOffer): Boolean {
        val id = modules.widgets.use { it.newId() }
        var ready = false
        try {
            ready = tied(id, offer) && setUp(id)
        } finally {
            if (!ready) modules.widgets.use { it.remove(id) }
        }
        if (ready) modules.widgets.use { it.placed(id, offer) }.let { placed -> upkeep.choose { it.copy(widgets = it.widgets + placed) } }
        return ready
    }

    fun remove(widget: PlacedWidget) {
        upkeep.choose { now -> now.copy(widgets = now.widgets.filter { it.id != widget.id }) }
        modules.widgets.use { it.remove(widget.id) }
    }

    private suspend fun tied(id: Int, offer: WidgetOffer) = modules.widgets.use { it.tie(id, offer) } || phone.agrees(modules.widgets.use { it.question(id, offer) })

    private suspend fun setUp(id: Int) = !modules.widgets.use { it.needsSetup(id) } || phone.answers { screen, code -> modules.widgets.use { it.setUp(id, screen, code) } }
}

package launcher.app

import android.app.Application
import kotlinx.coroutines.flow.MutableStateFlow
import launcher.contracts.View

/** Holds what lives as long as the app does, so that turning the phone or leaving the screen loses nothing. */
class LauncherApp : Application() {
    val view = MutableStateFlow(View())
    val phone by lazy { AndroidPhone(this) }
    val modules: Modules by lazy { Modules(this, view) { orchestrator.on(it) } }
    val orchestrator: Orchestrator by lazy { modules.logbook.use { it.watchCrashes() }; Orchestrator(modules, view, phone).also(Orchestrator::start) }
}

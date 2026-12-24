package launcher.app

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import android.view.View
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import launcher.contracts.App
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.PlacedWidget
import launcher.drawing.LauncherScreen

/** The one screen. It draws what there is to see and passes on what the person does. */
class MainActivity : ComponentActivity() {
    private val app get() = application as LauncherApp

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        app.phone.screen = this
        setContent {
            val view by app.view.collectAsState()
            // A home screen has nothing behind it.
            BackHandler { app.orchestrator.on(Event.Go(behind(view.page))) }
            LauncherScreen(view, ::icon, ::widget, app.orchestrator::on)
        }
        if (savedInstanceState == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onStart() {
        super.onStart()
        runCatching { app.modules.widgets.use { it.wake() } }
    }

    override fun onStop() {
        runCatching { app.modules.widgets.use { it.rest() } }
        super.onStop()
    }

    @Deprecated("Android's widgets still answer this way only.")
    @Suppress("DEPRECATION")
    override fun onActivityResult(requestCode: Int, resultCode: Int, data: Intent?) {
        super.onActivityResult(requestCode, resultCode, data)
        app.phone.answered(requestCode, resultCode)
    }

    override fun onResume() {
        super.onResume()
        app.phone.screen = this
        app.orchestrator.shown()
    }

    override fun onPause() {
        app.orchestrator.hidden()
        super.onPause()
    }

    override fun onDestroy() {
        if (app.phone.screen === this) app.phone.screen = null
        super.onDestroy()
    }

    /** What opened the launcher. Other apps can send these too, so none of them does more than show, listen or translate. */
    private fun handle(intent: Intent) = when (intent.action) {
        Intent.ACTION_ASSIST -> app.orchestrator.on(Event.Speak)
        Intent.ACTION_PROCESS_TEXT -> intent.getCharSequenceExtra(Intent.EXTRA_PROCESS_TEXT)?.toString()?.take(MOST_LETTERS)?.takeIf(String::isNotBlank)?.let(app.orchestrator::translate)
        else -> if (intent.hasCategory(Intent.CATEGORY_HOME)) app.orchestrator.on(Event.Go(Page.HOME)) else Unit
    }

    private fun behind(page: Page) = when (page) {
        Page.HOME, Page.DRAWER, Page.SETTINGS, Page.SETUP, Page.WIDGETS -> Page.HOME
        Page.ADD_WIDGET -> Page.WIDGETS
        else -> Page.SETTINGS
    }

    private fun widget(which: PlacedWidget): View? = runCatching { app.modules.widgets.use { it.view(which.id) { app.orchestrator.on(Event.Go(Page.WIDGETS)) } } }.getOrNull()

    private fun icon(which: App): Drawable? = runCatching { app.modules.scanner.use { it.icon(which) } }.getOrNull()

    private companion object {
        const val MOST_LETTERS = 5_000
    }
}

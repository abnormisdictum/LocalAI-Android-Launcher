package launcher.app

import android.content.Intent
import android.graphics.drawable.Drawable
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.BackHandler
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import launcher.contracts.App
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.drawing.LauncherScreen

/** The one screen. It draws what there is to see and passes on what the person does. */
class MainActivity : ComponentActivity() {
    private val app get() = application as LauncherApp

    override fun onCreate(state: Bundle?) {
        super.onCreate(state)
        enableEdgeToEdge()
        app.phone.screen = this
        setContent {
            val view by app.view.collectAsState()
            // A home screen has nothing behind it.
            BackHandler { app.orchestrator.on(Event.Go(if (view.page in setOf(Page.HOME, Page.DRAWER, Page.SETTINGS, Page.SETUP)) Page.HOME else Page.SETTINGS)) }
            LauncherScreen(view, ::icon, app.orchestrator::on)
        }
        if (state == null) handle(intent)
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        handle(intent)
    }

    override fun onResume() {
        super.onResume()
        app.phone.screen = this
        app.orchestrator.shown()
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

    private fun icon(which: App): Drawable? = runCatching { app.modules.scanner.use { it.icon(which) } }.getOrNull()

    private companion object {
        const val MOST_LETTERS = 5_000
    }
}

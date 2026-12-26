package launcher.drawing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.font.FontFamily
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.View

/** What the launcher noted about itself, to read and to share when something fails. */
@Composable
internal fun LogPage(view: View, on: (Event) -> Unit) = PageOf("Debug log", { on(Event.Go(Page.SETTINGS)) }) {
    Words("When something fails, share this log with whoever helps you. It stays on this phone until you do.")
    SwitchRow("Verbose", "Also note every step. Turn it on, make it fail again, then share the log", view.choices.verbose) { on(Event.Choose(view.choices.copy(verbose = it))) }
    WideButton("Share the log", Modifier.fillMaxWidth(), strong = true) { on(Event.ShareLog) }
    WideButton("Clear it", Modifier.fillMaxWidth()) { on(Event.ClearLog) }
    Words("Your API key and server address are left out. What you say, the answers and your messages aren't noted, but an error can hold a name or a few words. The newest lines are here to check:")
    Text(view.log.takeLast(MOST_LETTERS), style = Type.small.copy(fontFamily = FontFamily.Monospace), color = LocalPalette.current.ink)
}

private const val MOST_LETTERS = 6_000

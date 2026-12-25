package launcher.drawing

import android.view.ViewGroup
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.platform.ComposeView
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleRegistry
import androidx.lifecycle.setViewTreeLifecycleOwner
import androidx.savedstate.SavedStateRegistryController
import androidx.savedstate.SavedStateRegistryOwner
import androidx.savedstate.setViewTreeSavedStateRegistryOwner
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.StateFlow
import launcher.contracts.Event
import launcher.contracts.View

/** Puts the assistant into [window], as a bubble over other apps, drawn from [views] as the pages are. */
fun fillBubble(window: ViewGroup, views: StateFlow<View>, on: (Event) -> Unit) {
    // Compose looks for these at the top of the window, where an activity would have put them.
    val life = AlwaysOn()
    window.setViewTreeLifecycleOwner(life)
    window.setViewTreeSavedStateRegistryOwner(life)
    window.addView(ComposeView(window.context).apply { setContent {
        val view by views.collectAsState()
        val palette = palette(view.choices.theme, isSystemInDarkTheme(), LocalContext.current)
        MaterialTheme(scheme(palette)) { CompositionLocalProvider(LocalPalette provides palette) { BubbleOnScreen(view, on) } }
    } })
}

/** What an activity normally tells its views: that they are in use. A bubble is, as long as it is there. */
private class AlwaysOn : SavedStateRegistryOwner {
    override val lifecycle = LifecycleRegistry(this)
    private val saved = SavedStateRegistryController.create(this)
    override val savedStateRegistry get() = saved.savedStateRegistry

    init {
        saved.performRestore(null)
        lifecycle.currentState = Lifecycle.State.RESUMED
    }
}

/** The bubble, with what is going on below it. A tap opens that and listens; when all is quiet it closes by itself. */
@Composable
internal fun BubbleOnScreen(view: View, on: (Event) -> Unit) {
    val busy = view.listening || view.doing.isNotEmpty() || view.card != null || view.notice.isNotEmpty()
    var open by remember { mutableStateOf(true) }
    LaunchedEffect(busy, view.card) {
        if (busy) open = true else { delay(CLOSE_MS + view.lines.lastOrNull()?.text.orEmpty().length * LETTER_MS); open = false }
    }
    Column(Modifier.padding(6.dp), Arrangement.spacedBy(8.dp), if (view.bubbleLeft) Alignment.Start else Alignment.End) {
        Ball(open) { if (!open && !busy) on(Event.Speak); open = !open }
        if (open) Panel(view, on)
    }
}

@Composable
private fun Ball(open: Boolean, onClick: () -> Unit) {
    val colours = LocalPalette.current
    Box(
        Modifier.size(60.dp).clip(CircleShape).background(colours.accent).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = if (open) "Make the assistant small" else "Speak to the assistant" },
        contentAlignment = Alignment.Center,
    ) { Icon(Icons.wave, null, Modifier.size(34.dp), tint = colours.onAccent) }
}

/** The last answer, a question that waits, and the buttons. */
@Composable
private fun Panel(view: View, on: (Event) -> Unit) {
    val colours = LocalPalette.current
    Column(Modifier.width(320.dp).raised(RoundedCornerShape(28.dp)).background(colours.surface).padding(16.dp), Arrangement.spacedBy(10.dp)) {
        val words = view.writing.ifEmpty { view.lines.lastOrNull()?.text.orEmpty() }
        if (words.isNotEmpty() && view.card == null) Text(words, Modifier.heightIn(max = 220.dp).verticalScroll(rememberScrollState()), style = Type.body, color = colours.ink)
        if (view.notice.isNotEmpty()) Text(view.notice, Modifier.clickable { on(Event.ReadNotice) }, style = Type.body, color = colours.accent)
        if (view.doing.isNotEmpty() && view.card == null) Text(view.doing, style = Type.small, color = colours.soft)
        view.card?.let { CardOnScreen(it, on) }
        if (view.listening) VoiceLine(true, view.loudness)
        Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
            RoundButton(Icons.close, "Close") { on(Event.CloseBubble) }
            RoundButton(Icons.expand, "Open the launcher") { on(Event.ComeBack) }
            TalkButton(view, on)
        }
    }
}

private const val CLOSE_MS = 4_000L
private const val LETTER_MS = 60L

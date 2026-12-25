package launcher.drawing

import android.text.format.DateFormat
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.text.input.TextFieldLineLimits
import androidx.compose.foundation.text.input.clearText
import androidx.compose.foundation.text.input.rememberTextFieldState
import androidx.compose.foundation.text.selection.SelectionContainer
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalLocale
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.unit.dp
import java.util.Date
import kotlinx.coroutines.delay
import launcher.contracts.Event
import launcher.contracts.Line
import launcher.contracts.Page
import launcher.contracts.View
import launcher.contracts.Wake

/** The home screen: the time, what was said, the voice line, a few apps and the way to all of them. */
@Composable
internal fun HomePage(view: View, on: (Event) -> Unit) {
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp).padding(top = 20.dp, bottom = 8.dp), Arrangement.spacedBy(16.dp)) {
        Top(talking = view.lines.isNotEmpty(), on)
        Middle(view, Modifier.weight(1f).fillMaxWidth(), on)
        Status(view, on)
        view.card?.let { CardOnScreen(it, on) }
        VoiceLine(view.listening, view.loudness)
        AskBar(view, on)
        if (view.card == null) Dock(view, on)
    }
}

/** The conversation; until there is one, the widgets and a question. A long press on the empty part is for widgets, as on other home screens. */
@Composable
private fun Middle(view: View, modifier: Modifier, on: (Event) -> Unit) {
    if (view.lines.isNotEmpty() || view.writing.isNotEmpty()) return Box(modifier, Alignment.BottomStart) { Talk(view.lines, view.writing) }
    Column(modifier.pointerInput(on) { detectTapGestures(onLongPress = { on(Event.Go(Page.WIDGETS)) }) }, Arrangement.spacedBy(16.dp, Alignment.Bottom)) {
        if (view.choices.widgets.isNotEmpty()) Box(Modifier.weight(1f)) { WidgetsOnScreen(view.choices.widgets) }
        Text("What do you need?", Modifier.semantics { heading() }, style = if (view.choices.widgets.isEmpty()) Type.title else Type.answer, color = LocalPalette.current.ink)
    }
}

@Composable
private fun Top(talking: Boolean, on: (Event) -> Unit) {
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceBetween) {
        Clock(small = talking)
        Row {
            if (talking) RoundButton(Icons.new, "New chat") { on(Event.NewChat) }
            RoundButton(Icons.settings, "Settings") { on(Event.Go(Page.SETTINGS)) }
        }
    }
}

@Composable
private fun Clock(small: Boolean) {
    val context = LocalContext.current
    val locale = LocalLocale.current.platformLocale
    var now by remember { mutableLongStateOf(System.currentTimeMillis()) }
    LaunchedEffect(Unit) { while (true) { now = System.currentTimeMillis(); delay(MINUTE_MS - now % MINUTE_MS) } }
    Column {
        Text(DateFormat.getTimeFormat(context).format(Date(now)), style = if (small) Type.answer else Type.clock, color = LocalPalette.current.ink)
        Text(DateFormat.format(DateFormat.getBestDateTimePattern(locale, "EEEEdMMMM"), now).toString(), style = Type.body, color = LocalPalette.current.soft)
    }
}

/** What was said, with the newest at the bottom and in view. */
@Composable
private fun Talk(lines: List<Line>, writing: String) {
    val list = rememberLazyListState()
    LaunchedEffect(lines.size, writing.length) { list.scrollToItem(Int.MAX_VALUE - 1) }
    LazyColumn(state = list, verticalArrangement = Arrangement.spacedBy(16.dp)) {
        items(lines.size) { Said(lines[it]) }
        if (writing.isNotEmpty()) item { Text(writing, style = Type.body, color = LocalPalette.current.ink) }
    }
}

/** The person's own words are smaller and softer; a short answer is set large, to be read at a glance. */
@Composable
private fun Said(line: Line) = SelectionContainer {
    val style = if (!line.mine && line.text.length <= GLANCE) Type.answer else Type.body
    Text(line.text, Modifier.fillMaxWidth(), style = style, color = if (line.mine) LocalPalette.current.soft else LocalPalette.current.ink)
}

/** What the launcher is doing, what went wrong, and which parts are switched off. */
@Composable
private fun Status(view: View, on: (Event) -> Unit) {
    val colours = LocalPalette.current
    view.broken.forEach { module ->
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("“$module” stopped working and is off.", Modifier.weight(1f), style = Type.small, color = colours.ink)
            WideButton("Try again") { on(Event.TryAgain(module)) }
        }
    }
    if (view.notice.isNotEmpty()) Text(view.notice, Modifier.semantics { liveRegion = LiveRegionMode.Polite }.clickable { on(Event.ReadNotice) }, style = Type.body, color = colours.accent)
    if (view.doing.isNotEmpty()) Text(view.doing, Modifier.semantics { liveRegion = LiveRegionMode.Polite }, style = Type.small, color = colours.soft)
}

/** Typing, and the button to speak, send or stop. */
@Composable
private fun AskBar(view: View, on: (Event) -> Unit) {
    val colours = LocalPalette.current
    val words = rememberTextFieldState()
    val send = { if (words.text.isNotBlank()) { on(Event.Ask(words.text.trim().toString())); words.clearText() } }
    Row(Modifier.fillMaxWidth().raised(RoundedCornerShape(32.dp)).padding(start = 22.dp, top = 6.dp, end = 6.dp, bottom = 6.dp), verticalAlignment = Alignment.CenterVertically) {
        BasicTextField(
            words, Modifier.weight(1f).padding(vertical = 12.dp).semantics { contentDescription = "Ask or tell your phone" }, textStyle = Type.body.copy(color = colours.ink), lineLimits = TextFieldLineLimits.MultiLine(maxHeightInLines = 4),
            keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Send), onKeyboardAction = { send() }, cursorBrush = SolidColor(colours.accent),
            decorator = { field -> if (words.text.isEmpty()) Text(hint(view), style = Type.body, color = colours.soft); field() },
        )
        if (words.text.isNotBlank()) RoundButton(Icons.send, "Send", strong = true, onClick = send) else TalkButton(view, on)
    }
}

/** The button to speak, or to stop what goes on. */
@Composable
internal fun TalkButton(view: View, on: (Event) -> Unit) = when {
    view.listening -> RoundButton(Icons.stop, "Done speaking", strong = true) { on(Event.DoneSpeaking) }
    view.doing.isNotEmpty() && view.card == null -> RoundButton(Icons.stop, "Stop", strong = true) { on(Event.Stop) }
    else -> RoundButton(Icons.mic, "Speak", strong = true) { on(Event.Speak) }
}

private fun hint(view: View) = when {
    view.listening -> "Listening"
    view.choices.wake == Wake.NEVER -> "Type instead"
    else -> "Say “${view.choices.wakeWords}”, or type"
}

@Composable
private fun Dock(view: View, on: (Event) -> Unit) {
    val pinned = view.choices.pinned.mapNotNull { id -> view.apps.find { it.id == id } }
    Row(Modifier.fillMaxWidth(), Arrangement.SpaceEvenly) { pinned.forEach { AppTile(it, 54, Modifier.width(76.dp), on) } }
    Row(
        Modifier.fillMaxWidth().clip(RoundedCornerShape(22.dp)).clickable(role = Role.Button) { on(Event.Go(Page.DRAWER)) }.heightIn(min = 48.dp),
        Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally), Alignment.CenterVertically,
    ) {
        Icon(Icons.apps, null, tint = LocalPalette.current.ink)
        Text("All apps", style = Type.button, color = LocalPalette.current.ink)
    }
}

private const val MINUTE_MS = 60_000L
private const val GLANCE = 90

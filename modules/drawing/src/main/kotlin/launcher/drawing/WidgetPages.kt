package launcher.drawing

import android.view.View as AndroidView
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.PlacedWidget
import launcher.contracts.View

/** Where the widgets of other apps come from. */
internal val LocalWidgets = compositionLocalOf<(PlacedWidget) -> AndroidView?> { { null } }

/** The [widgets] on the home screen, one below the other. */
@Composable
internal fun WidgetsOnScreen(widgets: List<PlacedWidget>) = Column(Modifier.fillMaxWidth().verticalScroll(rememberScrollState()), Arrangement.spacedBy(12.dp)) {
    widgets.forEach { key(it.id) { WidgetOnScreen(it) } }
}

@Composable
private fun WidgetOnScreen(widget: PlacedWidget) {
    val source = LocalWidgets.current
    val shown = remember(widget.id) { source(widget) }
    if (shown == null) Words("“${widget.name}” is no longer on this phone.")
    else AndroidView({ shown }, Modifier.fillMaxWidth().height(widget.tall.dp))
}

/** The widgets that are on the home screen, and what to do with them. */
@Composable
internal fun WidgetsPage(view: View, on: (Event) -> Unit) = PageOf("Widgets", { on(Event.Go(Page.HOME)) }) {
    val widgets = view.choices.widgets
    val change = { now: List<PlacedWidget> -> on(Event.Choose(view.choices.copy(widgets = now))) }
    if (view.notice.isNotEmpty()) Text(view.notice, style = Type.body, color = LocalPalette.current.accent)
    if (widgets.isEmpty()) Words("Widgets show on the home screen while you aren't in a conversation.")
    widgets.forEachIndexed { at, widget ->
        Text(widget.name, Modifier.semantics { heading() }, style = Type.strong, color = LocalPalette.current.ink)
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            WideButton("Shorter", Modifier.weight(1f)) { change(widgets.with(at, widget.shorter())) }
            WideButton("Taller", Modifier.weight(1f)) { change(widgets.with(at, widget.taller())) }
        }
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            if (at > 0) WideButton("Move up", Modifier.weight(1f)) { change(widgets.movedUp(at)) }
            WideButton("Remove", Modifier.weight(1f)) { on(Event.RemoveWidget(widget)) }
        }
    }
    WideButton("Add a widget", Modifier.fillMaxWidth(), strong = true) { on(Event.Go(Page.ADD_WIDGET)) }
}

/** Every widget that the apps on the phone offer. */
@Composable
internal fun AddWidgetPage(view: View, on: (Event) -> Unit) = PageOf("Add a widget", { on(Event.Go(Page.WIDGETS)) }) {
    if (view.widgetOffers.isEmpty()) Words("No app on this phone offers a widget.")
    view.widgetOffers.groupBy { it.app }.forEach { (app, offers) ->
        Text(app.label, Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)
        offers.forEach { SettingRow(it.name, "", { on(Event.AddWidget(it)) }) { AppIcon(app, 36) } }
    }
}

private fun List<PlacedWidget>.with(at: Int, widget: PlacedWidget) = mapIndexed { index, old -> if (index == at) widget else old }

internal fun List<PlacedWidget>.movedUp(at: Int) = take(at - 1) + this[at] + this[at - 1] + drop(at + 1)

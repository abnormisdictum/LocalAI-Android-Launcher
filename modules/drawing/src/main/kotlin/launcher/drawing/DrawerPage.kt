package launcher.drawing

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.unit.dp
import launcher.contracts.App
import launcher.contracts.AppMenu
import launcher.contracts.DrawerStyle
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.View

/** Every app by name, with a search. It needs no server, voice or AI. */
@Composable
internal fun DrawerPage(view: View, on: (Event) -> Unit) {
    var wanted by rememberSaveable { mutableStateOf("") }
    val apps = searched(view.apps, wanted)
    Column(Modifier.fillMaxSize().padding(horizontal = 24.dp), Arrangement.spacedBy(12.dp)) {
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            RoundButton(Icons.back, "Back") { on(Event.Go(Page.HOME)) }
            Text("All apps", Modifier.weight(1f).semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)
            RoundButton(Icons.settings, "Change how the drawer looks") { on(Event.Go(Page.DRAWER_STYLE)) }
        }
        Apps(apps, view.choices.drawer, Modifier.weight(1f), on)
        OutlinedTextField(
            wanted, { wanted = it }, Modifier.fillMaxWidth().padding(bottom = 12.dp), label = { Text("Search apps") }, singleLine = true, textStyle = Type.body,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { apps.firstOrNull()?.let { on(Event.Open(it)) } },
        )
    }
}

/** The [apps] in the [style] the person chose. A list is a grid with one column. */
@Composable
private fun Apps(apps: List<App>, style: DrawerStyle, modifier: Modifier, on: (Event) -> Unit) {
    LazyVerticalGrid(GridCells.Fixed(columns(style)), modifier) {
        if (style == DrawerStyle.LETTERS) byLetter(apps).forEach { (letter, some) ->
            item(key = letter, span = { GridItemSpan(maxLineSpan) }) { Letter(letter) }
            items(some, key = App::id) { AppRow(it, icon = true, on) }
        } else items(apps, key = App::id) { AppInStyle(it, style, on) }
    }
}

private fun columns(style: DrawerStyle) = when (style) {
    DrawerStyle.GRID -> 4
    DrawerStyle.LARGE_GRID -> 3
    else -> 1
}

/** The [apps] under the first letter of their names; those that start with anything else are under "#". */
internal fun byLetter(apps: List<App>): Map<String, List<App>> = apps.groupBy { app -> app.label.take(1).uppercase().takeIf { it.any(Char::isLetter) } ?: "#" }

@Composable
private fun Letter(letter: String) = Text(letter, Modifier.padding(top = 16.dp).semantics { heading() }, style = Type.strong, color = LocalPalette.current.accent)

@Composable
private fun AppInStyle(app: App, style: DrawerStyle, on: (Event) -> Unit) = when (style) {
    DrawerStyle.GRID -> AppTile(app, 54, Modifier.padding(vertical = 12.dp), on)
    DrawerStyle.LARGE_GRID -> AppTile(app, 76, Modifier.padding(vertical = 14.dp), on)
    else -> AppRow(app, icon = style != DrawerStyle.NAMES, on)
}

/** The apps with [wanted] in their name; first those where a word starts with it. */
internal fun searched(apps: List<App>, wanted: String): List<App> {
    val words = wanted.trim()
    return apps.filter { words in it.label.lowercase() || it.label.contains(words, ignoreCase = true) }.sortedByDescending { " ${it.label}".contains(" $words", ignoreCase = true) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(app: App, icon: Boolean, on: (Event) -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "More", onLongClick = { on(Event.LongPress(app)) }) { on(Event.Open(app)) }.heightIn(min = if (icon) 64.dp else 48.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        if (icon) AppIcon(app, 44)
        Text(app.label, style = Type.body, color = LocalPalette.current.ink)
    }
}

/** What a long press on an app shows: what it can do, and what to do with it. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
internal fun MenuSheet(menu: AppMenu, on: (Event) -> Unit) {
    ModalBottomSheet({ on(Event.CloseMenu) }, containerColor = LocalPalette.current.ground) {
        Column(Modifier.padding(horizontal = 24.dp).navigationBarsPadding()) {
            Text(menu.app.label, Modifier.padding(bottom = 8.dp).semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)
            menu.shortcuts.forEach { SettingRow(it.label, "", { on(Event.OpenShortcut(it)) }) }
            SettingRow(if (menu.pinned) "Take off the home screen" else "Put on the home screen", "", { on(Event.Pin(menu.app, !menu.pinned)) })
            SettingRow("App info", "Permissions, storage and uninstall", { on(Event.AboutApp(menu.app)) })
        }
    }
}

@Composable
internal fun DrawerStylePage(view: View, on: (Event) -> Unit) = PageOf("App drawer", { on(Event.Go(Page.SETTINGS)) }) {
    DrawerStyle.entries.forEach { style -> nameOf(style).let { (name, about) -> ChoiceRow(name, about, style == view.choices.drawer) { on(Event.Choose(view.choices.copy(drawer = style))) } } }
    WideButton("See the drawer", Modifier.fillMaxWidth()) { on(Event.Go(Page.DRAWER)) }
}

internal fun nameOf(style: DrawerStyle) = when (style) {
    DrawerStyle.LIST -> "List" to "Icon and name, one below the other"
    DrawerStyle.NAMES -> "Names only" to "A tighter list without icons"
    DrawerStyle.LETTERS -> "By letter" to "A list under the letters A to Z"
    DrawerStyle.GRID -> "Grid" to "Four apps in a row"
    DrawerStyle.LARGE_GRID -> "Large grid" to "Three apps in a row, with bigger icons"
}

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
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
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
            Text("All apps", Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)
        }
        LazyColumn(Modifier.weight(1f)) { items(apps, key = App::id) { AppRow(it, on) } }
        OutlinedTextField(
            wanted, { wanted = it }, Modifier.fillMaxWidth().padding(bottom = 12.dp), label = { Text("Search apps") }, singleLine = true, textStyle = Type.body,
            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Go), keyboardActions = KeyboardActions { apps.firstOrNull()?.let { on(Event.Open(it)) } },
        )
    }
}

/** The apps with [wanted] in their name; first those where a word starts with it. */
internal fun searched(apps: List<App>, wanted: String): List<App> {
    val words = wanted.trim()
    return apps.filter { words in it.label.lowercase() || it.label.contains(words, ignoreCase = true) }.sortedByDescending { " ${it.label}".contains(" $words", ignoreCase = true) }
}

@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun AppRow(app: App, on: (Event) -> Unit) {
    Row(
        Modifier.fillMaxWidth().combinedClickable(onLongClickLabel = "More", onLongClick = { on(Event.LongPress(app)) }) { on(Event.Open(app)) }.heightIn(min = 64.dp),
        Arrangement.spacedBy(16.dp), Alignment.CenterVertically,
    ) {
        AppIcon(app, 44)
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

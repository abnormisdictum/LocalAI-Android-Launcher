package launcher.drawing

import android.text.format.DateUtils
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Checkbox
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.RadioButton
import androidx.compose.material3.Switch
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import launcher.contracts.Access
import launcher.contracts.Choices
import launcher.contracts.Event
import launcher.contracts.Model
import launcher.contracts.Page
import launcher.contracts.Pause
import launcher.contracts.ServerVoice
import launcher.contracts.firstFor
import launcher.contracts.Server
import launcher.contracts.SettingsPage
import launcher.contracts.Theme
import launcher.contracts.Use
import launcher.contracts.View
import launcher.contracts.Wake

/** The first start: each step can be skipped, and is in the settings later. */
@Composable
internal fun SetupPage(view: View, on: (Event) -> Unit) = PageOf("Make this your home screen", { on(Event.Go(Page.HOME)) }) {
    SettingRow("Connect to LocalAI", view.choices.server?.address ?: "The only server this app talks to", { on(Event.Go(Page.SERVER)) }) { Done(view.check.models.isNotEmpty()) }
    SETUP.forEach { access -> ACCESS.getValue(access).let { (name, why) -> SettingRow(name, why, { on(Event.Allow(access)) }) { Done(access in view.granted, "Allow") } } }
    SettingRow("How the AI treats you", "Optional: tell it how to talk and behave", { on(Event.Go(Page.WISHES)) }) { Done(view.choices.wishes.isNotEmpty(), "Write") }
    SettingRow("App drawer", nameOf(view.choices.drawer).first, { on(Event.Go(Page.DRAWER_STYLE)) }) { Done(false, "Choose") }
    SettingRow("Set as home app", "You can change back in Settings", { on(Event.BecomeHome) }) { Done(view.isHome) }
    SettingRow("Open it from anywhere", "Optional: choose it as your digital assistant app", { on(Event.OpenSettings(SettingsPage.ASSISTANT)) })
    WideButton("Start", Modifier.fillMaxWidth(), strong = true) { on(Event.Choose(view.choices.copy(setUp = true))); on(Event.Go(Page.HOME)) }
}

@Composable
private fun Done(done: Boolean, toDo: String = "Open") = Text(if (done) "Done" else toDo, style = Type.button, color = if (done) LocalPalette.current.soft else LocalPalette.current.accent)

@Composable
internal fun SettingsList(view: View, on: (Event) -> Unit) = PageOf("Settings", { on(Event.Go(Page.HOME)) }) {
    SettingRow("Your server", view.choices.server?.address ?: "Not connected yet", { on(Event.Go(Page.SERVER)) })
    SettingRow("Talking", "Models, voice and how you say yes", { on(Event.Go(Page.TALKING)) })
    SettingRow("Wake word", if (view.choices.wake == Wake.NEVER) "Off" else "“${view.choices.wakeWords}”", { on(Event.Go(Page.WAKE)) })
    SettingRow("Server or phone", "Who does the thinking, the listening and the voice", { on(Event.Go(Page.OFFLINE)) })
    SettingRow("Chats on your server", "One chat for ${inWords(view.choices.chatMinutes)}", { on(Event.Go(Page.CHATS)) })
    SettingRow("How the AI treats you", view.choices.wishes.ifEmpty { "Tell it how to talk and behave" }.lineSequence().first(), { on(Event.Go(Page.WISHES)) })
    SettingRow("Phone access", "Microphone, contacts, calls and texts", { on(Event.Go(Page.ACCESS)) })
    SettingRow("Calendars", "Which ones it reads", { on(Event.Go(Page.CALENDARS)) })
    SettingRow("Connections", "One server, nothing else", { on(Event.Go(Page.CONNECTIONS)) })
    SettingRow("Theme", nameOf(view.choices.theme).first, { on(Event.Go(Page.THEME)) })
    SettingRow("App drawer", nameOf(view.choices.drawer).first, { on(Event.Go(Page.DRAWER_STYLE)) })
    SettingRow("Widgets", if (view.choices.widgets.isEmpty()) "None on the home screen" else "${view.choices.widgets.size} on the home screen", { on(Event.Go(Page.WIDGETS)) })
    SettingRow("Home app and assistant", if (view.isHome) "This launcher is your home app" else "Not your home app yet", { on(Event.Go(Page.HOME_APP)) })
}

@Composable
internal fun ServerPage(view: View, on: (Event) -> Unit) = PageOf("Connect to LocalAI", { on(Event.Go(Page.SETTINGS)) }) {
    val saved = view.choices.server
    var address by remember(saved) { mutableStateOf(saved?.address ?: "https://") }
    var key by remember(saved) { mutableStateOf(saved?.apiKey.orEmpty()) }
    var plain by remember(saved) { mutableStateOf(saved?.plainAllowed ?: false) }
    Words("This is the only server the launcher ever talks to.")
    OutlinedTextField(address, { address = it }, Modifier.fillMaxWidth(), label = { Text("Server address") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri, autoCorrectEnabled = false))
    OutlinedTextField(key, { key = it }, Modifier.fillMaxWidth(), label = { Text("API key, if your server has one") }, singleLine = true, visualTransformation = PasswordVisualTransformation(), keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password))
    if (address.trim().startsWith("http://")) PlainWarning(plain) { plain = it }
    WideButton(if (view.check.busy) "Connecting" else "Connect", Modifier.fillMaxWidth(), strong = true) { if (!view.check.busy) on(Event.Connect(Server(address.trim(), key.trim(), plain))) }
    if (view.check.problem.isNotEmpty()) Text(view.check.problem, style = Type.body, color = LocalPalette.current.accent)
    if (view.check.models.isNotEmpty()) Words("Connected. Your chats go to a project called Launcher on your server.")
}

@Composable
private fun PlainWarning(allowed: Boolean, onChange: (Boolean) -> Unit) {
    Row(Modifier.toggleable(allowed, role = Role.Checkbox, onValueChange = onChange), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
        Checkbox(allowed, null)
        Text("This address isn't encrypted: others on the same network could read your key and your words. Use it only for a server at home.", Modifier.weight(1f), style = Type.small, color = LocalPalette.current.ink)
    }
}

@Composable
internal fun TalkingPage(view: View, on: (Event) -> Unit) = PageOf("Talking", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    SwitchRow("Read answers aloud", "When you asked by voice", choices.speakReplies) { on(Event.Choose(choices.copy(speakReplies = it))) }
    SwitchRow("Say yes by tap only", "Then nobody else in the room can agree for you", choices.tapOnly) { on(Event.Choose(choices.copy(tapOnly = it))) }
    SwitchRow("Keep the conversation going", "Listens again after each spoken answer, until you say nothing", choices.keepListening) { on(Event.Choose(choices.copy(keepListening = it))) }
    PauseChoice(choices.pause) { on(Event.Choose(choices.copy(pause = it))) }
    if (view.check.problem.isNotEmpty()) Text(view.check.problem, style = Type.body, color = LocalPalette.current.accent)
    Words("These models are on your server. To use this phone's instead, go to Settings, Server or phone.")
    ModelChoice("Thinking", Use.CHAT, view.check.models, choices.chatModel) { on(Event.Choose(choices.copy(chatModel = it))) }
    ModelChoice("Listening", Use.HEAR, view.check.models, choices.hearModel) { on(Event.Choose(choices.copy(hearModel = it))) }
    ModelChoice("Voice", Use.SPEAK, view.check.models, choices.speakModel) { on(Event.Choose(choices.copy(speakModel = it, voice = view.check.voices.firstFor(it)))) }
    VoiceChoice(view, on)
    WideButton("Hear this voice", Modifier.fillMaxWidth()) { on(Event.TryVoice) }
    if (view.notice.isNotEmpty()) Text(view.notice, style = Type.body, color = LocalPalette.current.accent)
}

@Composable
private fun PauseChoice(chosen: Pause, onChoose: (Pause) -> Unit) {
    Text("When you stop talking", Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)
    PAUSES.forEach { (pause, words) -> ChoiceRow(words.first, words.second, pause == chosen) { onChoose(pause) } }
}

/** One of the voices that the server names for the model, or the server's own choice. */
@Composable
private fun VoiceChoice(view: View, on: (Event) -> Unit) {
    val voices = view.check.voices.filter { it.model in setOf("", view.choices.speakModel) }
    val chosen = voices.find { it.id == view.choices.voice }
    val first = if (voices.any { it.needed }) emptyList() else listOf(ServerVoice("", OWN))
    fun choose(voice: String) = on(Event.Choose(view.choices.copy(voice = voice)))
    if (voices.isNotEmpty()) DropDown("Which voice", chosen?.name ?: view.choices.voice.ifEmpty { OWN }, (first + voices).map { it.name }) { index -> choose((first + voices)[index].id) }
    if (chosen == null) VoiceName(view.choices, on)
}

private const val OWN = "The server's choice"

/** Many voice models have several voices, by name. */
@Composable
private fun VoiceName(choices: Choices, on: (Event) -> Unit) {
    var name by remember(choices.voice) { mutableStateOf(choices.voice) }
    OutlinedTextField(name, { name = it; on(Event.Choose(choices.copy(voice = it.trim()))) }, Modifier.fillMaxWidth(), label = { Text("Voice name, or empty for the server's choice") }, singleLine = true)
}

@Composable
private fun ModelChoice(title: String, use: Use, models: List<Model>, chosen: String, onChoose: (String) -> Unit) {
    val fitting = models.filter { use in it.uses }
    Text(title, Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)
    if (fitting.isEmpty()) Words(chosen.ifEmpty { "Your server has no model for this yet." })
    fitting.forEach { ChoiceRow(it.id, "", it.id == chosen) { onChoose(it.id) } }
}

@Composable
internal fun AccessPage(view: View, on: (Event) -> Unit) = PageOf("What it can use", { on(Event.Go(Page.SETTINGS)) }) {
    ACCESS.filterKeys { it in view.offered }.forEach { (access, words) -> SettingRow(words.first, words.second, { on(Event.Allow(access)) }) { Text(if (access in view.granted) "Allowed" else "Allow", style = Type.button, color = if (access in view.granted) LocalPalette.current.soft else LocalPalette.current.accent) } }
    Words("Calls, texts, replies and WhatsApp messages always wait for your yes. Login codes in your texts and notifications are hidden and never sent to your server.")
    Words("If Android refuses texts, calls or notifications because the app wasn't installed from a store: open the app's page, tap the three dots, then “Allow restricted settings”.")
    WideButton("Open the app's page", Modifier.fillMaxWidth()) { on(Event.OpenSettings(SettingsPage.THIS_APP)) }
}

@Composable
internal fun ThemePage(view: View, on: (Event) -> Unit) = PageOf("Theme", { on(Event.Go(Page.SETTINGS)) }) {
    Theme.entries.forEach { theme -> nameOf(theme).let { (name, about) -> ChoiceRow(name, about, theme == view.choices.theme) { on(Event.Choose(view.choices.copy(theme = theme))) } } }
    Words("All themes are packed into the app. You can also say “switch to dark”.")
}

@Composable
internal fun ConnectionsPage(view: View, on: (Event) -> Unit) = PageOf("One server, nothing else", { on(Event.Go(Page.SETTINGS)) }) {
    if (view.visits.isEmpty()) Words("No connections since the launcher started.")
    view.visits.forEach { SettingRow(it.host, "Last connected " + DateUtils.getRelativeTimeSpanString(it.at, System.currentTimeMillis(), DateUtils.MINUTE_IN_MILLIS), {}) }
    Words("This list is kept by the only part of the launcher that can open a connection. Apps you open from here use their own connections.")
}

@Composable
internal fun HomeAppPage(view: View, on: (Event) -> Unit) = PageOf("Home app and assistant", { on(Event.Go(Page.SETTINGS)) }) {
    SettingRow("Home app", if (view.isHome) "This launcher is your home app" else "Opens when you go home. You can change back here at any time", { on(if (view.isHome) Event.OpenSettings(SettingsPage.HOME) else Event.BecomeHome) })
    SettingRow("Assistant", "Listens when you hold the power button or swipe from a corner. Choose this launcher as the digital assistant app", { on(Event.OpenSettings(SettingsPage.ASSISTANT)) })
}

@Composable
internal fun SwitchRow(title: String, detail: String, on: Boolean, onChange: (Boolean) -> Unit) = SettingRow(title, detail, { onChange(!on) }) { Switch(on, onChange) }

@Composable
internal fun ChoiceRow(title: String, detail: String, chosen: Boolean, onChoose: () -> Unit) = SettingRow(title, detail, onChoose) { RadioButton(chosen, onChoose) }

private fun nameOf(theme: Theme) = when (theme) {
    Theme.FOLLOW_PHONE -> "Follow my phone" to "Light or dark, as your phone is set"
    Theme.LIGHT -> "Light" to "Always light"
    Theme.DARK -> "Dark" to "Always dark"
    Theme.BLACK -> "Black" to "Saves power on OLED screens"
    Theme.HIGH_CONTRAST -> "High contrast" to "Strongest text and outlines"
    Theme.WALLPAPER -> "Wallpaper colours" to "Android 12 or newer"
}

private val PAUSES = listOf(
    Pause.SHORT to ("Answer quickly" to "After a short pause"),
    Pause.NORMAL to ("Normal" to "After about a second"),
    Pause.LONG to ("Give me time" to "After about two seconds, for when you think as you talk"),
)

private val SETUP = listOf(Access.MICROPHONE, Access.CONTACTS)

private val ACCESS = mapOf(
    Access.MICROPHONE to ("Microphone" to "Only while you talk to it"),
    Access.NOTIFY to ("Show notifications" to "Show how downloads go, and that it listens for the wake word in every app"),
    Access.HOME_NETWORK to ("Home network" to "To reach a server at home, on Android 17 or newer"),
    Access.CONTACTS to ("Contacts" to "So that “call Dad” works"),
    Access.CALENDAR to ("Calendar" to "Tell you what is on, and add to it after your yes"),
    Access.PHONE to ("Phone" to "Place calls, after your yes"),
    Access.MISSED_CALLS to ("Missed calls" to "Tell you who called"),
    Access.SEND_TEXTS to ("Send texts" to "After your yes"),
    Access.READ_TEXTS to ("Read texts" to "Tell you what people wrote"),
    Access.NOTIFICATIONS to ("Read notifications" to "Tell you what waits, and reply after your yes. Turn it on or off in Android's settings"),
    Access.BRIGHTNESS to ("Brightness" to "Change how bright the screen is"),
)

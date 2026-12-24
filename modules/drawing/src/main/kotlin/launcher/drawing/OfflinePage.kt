package launcher.drawing

import android.text.format.Formatter
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.LinearProgressIndicator
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import launcher.contracts.Arriving
import launcher.contracts.Event
import launcher.contracts.Offer
import launcher.contracts.Page
import launcher.contracts.PhoneUse
import launcher.contracts.Use
import launcher.contracts.View

/** Everything about working without the server: when, with which models, and where to get them. */
@Composable
internal fun OfflinePage(view: View, on: (Event) -> Unit) = PageOf("Without the server", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    val offline = view.offline
    Words("With models on this phone, it can listen, think and speak by itself. It is slower than your server and makes more mistakes.")
    if (view.notice.isNotEmpty()) Text(view.notice, style = Type.body, color = LocalPalette.current.accent)
    offline.arriving?.let { ArrivingRow(it) { on(Event.StopFetch) } }
    Title("When the phone answers")
    WHEN.forEach { (use, words) -> ChoiceRow(words.first, words.second, use == choices.phoneUse) { on(Event.Choose(choices.copy(phoneUse = use))) } }
    USES.forEach { (use, title) ->
        Title(title)
        offline.kept.find { it.use == use }?.let { kept -> SettingRow(kept.name, "On this phone, ${size(kept.bytes)}", {}) { WideButton("Remove") { on(Event.Drop(use)) } } }
        offline.offers.filter { it.use == use && offline.kept.none { kept -> kept.name == it.name } }.forEach { OfferRow(it, on) }
    }
    Title("From elsewhere")
    if (offline.onServer.isEmpty()) Words("Put model files into a folder named Models in your files on the server, and they show here.")
    offline.onServer.forEach { OfferRow(it.copy(about = "On your server"), on) }
    SettingRow("Pick a file on this phone", ".gguf for thinking, .tar.bz2 for listening and the voice", { on(Event.PickModel) })
    LinkForm(on)
    SwitchRow("Download over mobile data", "Otherwise only on Wi-Fi", choices.anyNetwork) { on(Event.Choose(choices.copy(anyNetwork = it))) }
    Words("${size(offline.free)} free on this phone. Nothing is downloaded until you ask for it here.")
}

@Composable
private fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)

@Composable
private fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

@Composable
private fun OfferRow(offer: Offer, on: (Event) -> Unit) =
    SettingRow(offer.name, listOf(offer.about, if (offer.bytes > 0) size(offer.bytes) else "").filter(String::isNotEmpty).joinToString(", "), { on(Event.Fetch(offer)) }) { Text("Download", style = Type.button, color = LocalPalette.current.accent) }

@Composable
private fun ArrivingRow(arriving: Arriving, onStop: () -> Unit) {
    val far = if (arriving.whole > 0) arriving.bytes.toFloat() / arriving.whole else 0f
    val words = when { arriving.bytes == 0L -> "Starting"; far >= 1f -> "Checking and unpacking"; else -> size(arriving.bytes) + if (arriving.whole > 0) " of ${size(arriving.whole)}" else "" }
    SettingRow(arriving.name, words, onStop) { Text("Stop", style = Type.button, color = LocalPalette.current.accent) }
    LinearProgressIndicator({ far }, Modifier.fillMaxWidth(), color = LocalPalette.current.accent, trackColor = LocalPalette.current.line)
}

/** A model from any address the person knows, with its fingerprint when they have it. */
@Composable
private fun LinkForm(on: (Event) -> Unit) {
    var link by rememberSaveable { mutableStateOf("") }
    var print by rememberSaveable { mutableStateOf("") }
    OutlinedTextField(link, { link = it.trim() }, Modifier.fillMaxWidth(), label = { Text("Link to a model file") }, singleLine = true, keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Uri))
    OutlinedTextField(print, { print = it.trim().lowercase() }, Modifier.fillMaxWidth(), label = { Text("Its SHA-256 fingerprint, if you have it") }, singleLine = true)
    Words("The launcher checks files against their fingerprint. Hugging Face sends one along. From elsewhere, without one, nobody can tell whether the file was changed, so use only sources you trust.")
    if (link.isNotEmpty()) WideButton("Download from this link", Modifier.fillMaxWidth(), strong = true) { on(Event.Fetch(Offer(link.substringBefore('?').substringAfterLast('/').ifEmpty { "Model" }, link, print = print))) }
}

private val WHEN = listOf(
    PhoneUse.NEVER to ("Never" to "Only your server answers"),
    PhoneUse.WHEN_AWAY to ("When the server is away" to "Your server first, then this phone"),
    PhoneUse.ALWAYS to ("Always" to "Your words stay on this phone where it has a model"),
)
private val USES = listOf(Use.CHAT to "Thinking", Use.HEAR to "Listening", Use.SPEAK to "Voice")

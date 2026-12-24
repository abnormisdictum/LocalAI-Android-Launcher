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
import launcher.contracts.Download
import launcher.contracts.Event
import launcher.contracts.Offer
import launcher.contracts.Page
import launcher.contracts.PhoneUse
import launcher.contracts.Use
import launcher.contracts.View

/** Who thinks, listens and speaks, the server or this phone, each on its own; and the models for the phone. */
@Composable
internal fun OfflinePage(view: View, on: (Event) -> Unit) = PageOf("Server or phone", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    val offline = view.offline
    Words("With models on this phone, it can think, listen and speak without your server. It is slower than your server and makes more mistakes.")
    if (view.notice.isNotEmpty()) Text(view.notice, style = Type.body, color = LocalPalette.current.accent)
    if (offline.downloads.isNotEmpty()) Title("Downloads")
    offline.downloads.forEach { DownloadRow(it, on) }
    USES.forEach { (use, title) ->
        Title(title)
        PhoneUseChoice(choices.phoneUse.getValue(use), offline.kept.any { it.use == use }) { on(Event.Choose(choices.copy(phoneUse = choices.phoneUse + (use to it)))) }
        offline.kept.find { it.use == use }?.let { kept -> SettingRow(kept.name, "On this phone, ${size(kept.bytes)}", {}) { WideButton("Remove") { on(Event.Drop(use)) } } }
        offline.offers.filter { it.use == use && offline.kept.none { kept -> kept.name == it.name } }.forEach { OfferRow(it, offline.downloads, on) }
    }
    Title("From elsewhere")
    if (offline.onServer.isEmpty()) Words("Put model files into a folder named Models in your files on the server, and they show here.")
    offline.onServer.forEach { OfferRow(it.copy(about = "On your server"), offline.downloads, on) }
    SettingRow("Pick a file on this phone", ".gguf for thinking, .tar.bz2 for listening and the voice", { on(Event.PickModel) })
    LinkForm(on)
    SwitchRow("Download over mobile data", "Otherwise only on Wi-Fi", choices.anyNetwork) { on(Event.Choose(choices.copy(anyNetwork = it))) }
    Words("${size(offline.free)} free on this phone. Nothing is downloaded until you ask for it here.")
}

/** Without a model on the phone the server does it, whatever is [chosen]; then it says so. */
@Composable
private fun PhoneUseChoice(chosen: PhoneUse, hasModel: Boolean, onChoose: (PhoneUse) -> Unit) {
    WHO.forEach { (use, words) -> ChoiceRow(words.first, words.second, use == chosen) { onChoose(use) } }
    if (chosen != PhoneUse.NEVER && !hasModel) Text("There is no model for this on your phone yet, so your server does it. Download one here.", style = Type.body, color = LocalPalette.current.accent)
}

@Composable
private fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)

@Composable
private fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

/** One tap adds it to the [downloads]; there it can be stopped. */
@Composable
private fun OfferRow(offer: Offer, downloads: List<Download>, on: (Event) -> Unit) {
    val added = downloads.any { it.offer.id == offer.id }
    SettingRow(offer.name, listOf(offer.about, if (offer.bytes > 0) size(offer.bytes) else "").filter(String::isNotEmpty).joinToString(", "), { if (!added) on(Event.Fetch(offer)) }) { Link(if (added) "Added" else "Download", !added) }
}

@Composable
private fun DownloadRow(download: Download, on: (Event) -> Unit) {
    val offer = download.offer
    if (download.problem.isNotEmpty()) {
        SettingRow(offer.name, download.problem, { on(Event.StopFetch(offer)) }) { Link("Remove") }
        if (offer.link.isNotEmpty()) WideButton("Try ${offer.name} again", Modifier.fillMaxWidth()) { on(Event.Fetch(offer)) }
        return
    }
    SettingRow(offer.name, progress(download), { on(Event.StopFetch(offer)) }) { Link("Stop") }
    if (download.started) LinearProgressIndicator({ share(download) }, Modifier.fillMaxWidth(), color = LocalPalette.current.accent, trackColor = LocalPalette.current.line)
}

@Composable
private fun Link(text: String, strong: Boolean = true) = Text(text, style = Type.button, color = if (strong) LocalPalette.current.accent else LocalPalette.current.soft)

@Composable
private fun progress(download: Download): String = when {
    !download.started -> "Waiting for its turn"
    download.bytes == 0L -> "Starting"
    share(download) >= 1f -> "Checking and unpacking"
    else -> size(download.bytes) + if (download.whole > 0) " of ${size(download.whole)}" else ""
}

/** How much of [download] is here, from 0 to 1. */
private fun share(download: Download) = if (download.whole > 0) download.bytes.toFloat() / download.whole else 0f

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

private val WHO = listOf(
    PhoneUse.NEVER to ("Server" to "Only your server does it"),
    PhoneUse.WHEN_AWAY to ("Server, then phone" to "This phone steps in when the server is away"),
    PhoneUse.ALWAYS to ("This phone" to "Your server isn't asked"),
)
private val USES = listOf(Use.CHAT to "Thinking", Use.HEAR to "Listening", Use.SPEAK to "Voice")

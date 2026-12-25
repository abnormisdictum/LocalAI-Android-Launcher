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
import androidx.compose.ui.text.input.KeyboardType
import launcher.contracts.Download
import launcher.contracts.Event
import launcher.contracts.Offer
import launcher.contracts.View

/** What is being downloaded; each can be stopped. */
@Composable
internal fun Downloads(downloads: List<Download>, on: (Event) -> Unit) {
    if (downloads.isNotEmpty()) Title("Downloads")
    downloads.forEach { DownloadRow(it, on) }
}

/** Models that the launcher doesn't know itself. Few people need this, so it is folded up. */
@Composable
internal fun OtherModels(view: View, on: (Event) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    val offline = view.offline
    SettingRow("Other models for this phone", "From your server's files, this phone or a link", { open = !open }) { Link(if (open) "Hide" else "Show") }
    if (!open) return
    if (offline.onServer.isEmpty()) Words("Put model files into a folder named Models in your files on the server, and they show here.")
    offline.onServer.forEach { OfferRow(it.copy(about = "On your server"), offline.downloads, on) }
    SettingRow("Pick a file on this phone", ".gguf for thinking, .tar.bz2 for listening and the voice", { on(Event.PickModel) })
    LinkForm(on)
}

@Composable
internal fun size(bytes: Long): String = Formatter.formatShortFileSize(LocalContext.current, bytes)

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

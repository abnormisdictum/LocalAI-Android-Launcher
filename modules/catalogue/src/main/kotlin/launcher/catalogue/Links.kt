package launcher.catalogue

import java.net.URLEncoder
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.Link
import launcher.contracts.Problem

/** The link that makes another app do [action], or null when no link does. */
internal fun linkFor(action: Action, apps: List<App>): Link? = when (action) {
    is Action.Timer -> Link("android.intent.action.SET_TIMER", extras = mapOf(ALARM + "LENGTH" to action.seconds, ALARM + "MESSAGE" to action.label, ALARM + "SKIP_UI" to true))
    is Action.Alarm -> Link("android.intent.action.SET_ALARM", extras = mapOf(ALARM + "HOUR" to action.hour, ALARM + "MINUTES" to action.minute, ALARM + "MESSAGE" to action.label, ALARM + "SKIP_UI" to true))
    is Action.Navigate -> route(action.place, apps)
    is Action.Play -> Link("android.media.action.MEDIA_PLAY_FROM_SEARCH", app = action.app?.id.orEmpty(), extras = mapOf("query" to action.what, "android.intent.extra.focus" to "vnd.android.cursor.item/*"))
    is Action.SearchWeb -> Link("android.intent.action.WEB_SEARCH", extras = mapOf("query" to action.words))
    is Action.WriteWhatsApp -> whatsApp(action)
    else -> null
}

/** Google Maps can start the route at once; any other maps app shows the place. */
private fun route(place: String, apps: List<App>) =
    if (apps.any { it.id == GOOGLE_MAPS }) Link(VIEW, "google.navigation:q=" + encoded(place), GOOGLE_MAPS) else Link(VIEW, "geo:0,0?q=" + encoded(place))

private fun whatsApp(action: Action.WriteWhatsApp): Link {
    if (!action.to.number.startsWith("+")) throw Problem("WhatsApp needs ${action.to.name}'s number with its country code, such as +44. Add it in your contacts.")
    return Link(VIEW, "https://wa.me/${action.to.number.filter(Char::isDigit)}?text=" + encoded(action.text), "com.whatsapp")
}

private fun encoded(text: String) = URLEncoder.encode(text, "UTF-8").replace("+", "%20")

private const val VIEW = "android.intent.action.VIEW"
private const val ALARM = "android.intent.extra.alarm."
private const val GOOGLE_MAPS = "com.google.android.apps.maps"

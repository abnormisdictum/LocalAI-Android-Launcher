package launcher.drawing

import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import launcher.contracts.Event
import launcher.contracts.OwnCalendar
import launcher.contracts.Page
import launcher.contracts.View

/** Every calendar on the phone, and whether the launcher uses it. */
@Composable
internal fun CalendarsPage(view: View, on: (Event) -> Unit) = PageOf("Calendars", { on(Event.Go(Page.SETTINGS)) }) {
    val off = view.choices.calendarsOff
    fun use(calendar: OwnCalendar, yes: Boolean) = on(Event.Choose(view.choices.copy(calendarsOff = if (yes) off - calendar.id else off + calendar.id)))
    Words("The launcher uses the calendars that your apps, such as DAVx5, put into Android's shared store. An app that keeps its events to itself doesn't show here.")
    if (view.notice.isNotEmpty()) Text(view.notice, style = Type.body, color = LocalPalette.current.accent)
    view.calendars.forEach { calendar -> SwitchRow(calendar.name.ifEmpty { "Without a name" }, about(calendar), calendar.id !in off) { use(calendar, it) } }
    if (view.calendars.isEmpty()) Words("There are no calendars in that store yet.")
}

private fun about(calendar: OwnCalendar) = listOfNotNull(
    calendar.account.ifEmpty { null },
    if (calendar.synced) null else "not synced, so its events aren't on this phone",
    if (calendar.writable) null else "can only be read",
).joinToString(", ")

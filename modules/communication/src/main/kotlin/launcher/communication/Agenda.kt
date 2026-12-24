package launcher.communication

import java.time.LocalDate
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.time.format.FormatStyle
import launcher.contracts.Appointment
import launcher.contracts.Days

/** What is [on] in [days], in words: one line each, under its day when there are several. */
fun agenda(on: List<Appointment>, days: Days, today: LocalDate): String {
    if (on.isEmpty()) return nameOf(days.first, today) + (if (days.first == days.last) "" else " to " + nameOf(days.last, today)) + ": nothing in your calendar."
    return on.groupBy { maxOf(it.from.toLocalDate(), days.first) }.entries.joinToString("\n") { (day, some) -> nameOf(day, today) + ":\n" + some.joinToString("\n", transform = ::line) }
}

private fun line(one: Appointment) = (if (one.allDay) "All day" else "${clock(one.from)} to ${clock(one.until)}") + ", ${one.title}" + if (one.place.isEmpty()) "" else ", ${one.place}"

/** When [one] is, in full, for the person to check. */
internal fun whenIs(one: Appointment, today: LocalDate = LocalDate.now()): String = "${nameOf(one.from.toLocalDate(), today)}, " + if (one.allDay) "all day" else "${clock(one.from)} to ${clock(one.until)}"

/** "Tomorrow, Friday 25 December". */
private fun nameOf(day: LocalDate, today: LocalDate): String {
    val near = when (day) { today -> "Today, "; today.plusDays(1) -> "Tomorrow, "; else -> "" }
    return near + day.format(DateTimeFormatter.ofPattern(if (day.year == today.year) "EEEE d MMMM" else "EEEE d MMMM yyyy"))
}

private fun clock(time: LocalDateTime) = time.format(DateTimeFormatter.ofLocalizedTime(FormatStyle.SHORT))

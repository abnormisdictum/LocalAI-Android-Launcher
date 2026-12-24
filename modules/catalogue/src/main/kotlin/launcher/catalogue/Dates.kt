package launcher.catalogue

import java.time.DateTimeException
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.Month
import java.time.temporal.TemporalAdjusters.next
import java.time.temporal.TemporalAdjusters.nextOrSame
import launcher.contracts.Days

/** Days as people say them. */

/** The days that [text] names, seen from [today] ("tomorrow", "this week", "3 March"), or null when it names anything else too. */
internal fun days(text: String, today: LocalDate): Days? = when (val said = plain(text).removePrefix("on ").removePrefix("for ")) {
    "this week" -> Days(today, today.with(nextOrSame(DayOfWeek.SUNDAY)))
    "next week" -> today.with(next(DayOfWeek.MONDAY)).let { Days(it, it.plusDays(6)) }
    "this weekend", "the weekend", "at the weekend" -> today.with(nextOrSame(DayOfWeek.SUNDAY)).let { Days(maxOf(today, it.minusDays(1)), it) }
    else -> day(said, today)?.let(::Days)
}

/** The one day that [text] names, seen from [today]; null when it names none. */
internal fun day(text: String, today: LocalDate): LocalDate? {
    val said = plain(text).removePrefix("on ")
    return when (said) {
        "today", "tonight", "this evening", "this afternoon" -> today
        "tomorrow" -> today.plusDays(1)
        "the day after tomorrow", "day after tomorrow" -> today.plusDays(2)
        else -> weekday(said, today) ?: written(said) ?: date(said, today)
    }
}

/** A weekday is the next one to come, and "next Friday" is never today. */
private fun weekday(said: String, today: LocalDate): LocalDate? {
    val named = DayOfWeek.entries.find { it.name.lowercase() == said.removePrefix("next ").removePrefix("this ") } ?: return null
    return today.with(if (said.startsWith("next ")) next(named) else nextOrSame(named))
}

/** "2026 12 27", which is how [plain] leaves 2026-12-27. */
private fun written(said: String): LocalDate? = Regex("(\\d{4}) (\\d{1,2}) (\\d{1,2})").matchEntire(said)?.destructured?.let { (year, month, day) -> dateOf(year.toInt(), month.toInt(), day.toInt()) }

private val DAY_FIRST = Regex("(?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: of)? (\\p{L}{3,})(?: (\\d{4}))?")
private val MONTH_FIRST = Regex("(\\p{L}{3,}) (?:the )?(\\d{1,2})(?:st|nd|rd|th)?(?: (\\d{4}))?")

/** "3 March" or "March 3rd". Without a year, it is the next one to come. */
private fun date(said: String, today: LocalDate): LocalDate? {
    val (day, name, year) = DAY_FIRST.matchEntire(said)?.destructured?.toList() ?: MONTH_FIRST.matchEntire(said)?.destructured?.let { (name, day, year) -> listOf(day, name, year) } ?: return null
    val month = Month.entries.find { it.name.lowercase().startsWith(name) } ?: return null
    if (year.isNotEmpty()) return dateOf(year.toInt(), month.value, day.toInt())
    return dateOf(today.year, month.value, day.toInt())?.let { if (it < today) dateOf(today.year + 1, month.value, day.toInt()) else it }
}

private fun dateOf(year: Int, month: Int, day: Int): LocalDate? = try { LocalDate.of(year, month, day) } catch (_: DateTimeException) { null }

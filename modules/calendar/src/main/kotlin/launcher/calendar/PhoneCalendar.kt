package launcher.calendar

import android.content.ContentUris
import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.provider.CalendarContract.Attendees
import android.provider.CalendarContract.Calendars
import android.provider.CalendarContract.Events
import android.provider.CalendarContract.Instances
import android.provider.CalendarContract.Reminders
import java.time.Instant
import java.time.LocalDateTime
import java.time.ZoneId
import java.time.ZoneOffset
import launcher.contracts.Appointment
import launcher.contracts.Days
import launcher.contracts.OwnCalendar
import launcher.contracts.Problem

/** Reads the calendars on the phone, and adds to one. It never changes, deletes or shares what is there. */
class PhoneCalendar(private val context: Context) {

    /** What is on in [days], in all calendars the person shows, the earliest first. What they declined is left out. */
    fun on(days: Days): List<Appointment> = allowed {
        // Days without a time are kept in UTC, so the search reaches a day further on both sides.
        val address = Instances.CONTENT_URI.buildUpon().also { ContentUris.appendId(it, millis(days.first.minusDays(1).atStartOfDay())); ContentUris.appendId(it, millis(days.last.plusDays(2).atStartOfDay())) }.build()
        val shown = "${Instances.VISIBLE} = 1 AND ${Instances.SELF_ATTENDEE_STATUS} != ${Attendees.ATTENDEE_STATUS_DECLINED}"
        context.contentResolver.query(address, COLUMNS, shown, null, Instances.BEGIN)?.use { rows(it, ::appointment) }.orEmpty()
            .filter { it.from < days.last.plusDays(1).atStartOfDay() && (it.until > days.first.atStartOfDay() || it.from >= days.first.atStartOfDay()) }.sortedBy { it.from }
    }

    /** The calendar that new appointments go to: the person's main one. */
    fun main(): OwnCalendar = allowed {
        context.contentResolver.query(Calendars.CONTENT_URI, arrayOf(Calendars._ID, Calendars.CALENDAR_DISPLAY_NAME), "${Calendars.VISIBLE} = 1 AND ${Calendars.CALENDAR_ACCESS_LEVEL} >= ${Calendars.CAL_ACCESS_CONTRIBUTOR}", null, "${Calendars.IS_PRIMARY} DESC, ${Calendars._ID}")
            ?.use { row -> if (row.moveToNext()) OwnCalendar(row.getLong(0), row.getString(1).orEmpty()) else null }
    } ?: throw Problem("There is no calendar on this phone that the launcher can add to.")

    /** Puts [what] into [calendar], with the reminder that calendar gives by default. Nobody is invited. */
    fun add(what: Appointment, calendar: OwnCalendar): Unit = allowed {
        val added = context.contentResolver.insert(Events.CONTENT_URI, values(what, calendar)) ?: throw Problem("The calendar didn't take it.")
        val reminder = ContentValues().apply { put(Reminders.EVENT_ID, ContentUris.parseId(added)); put(Reminders.MINUTES, Reminders.MINUTES_DEFAULT); put(Reminders.METHOD, Reminders.METHOD_DEFAULT) }
        context.contentResolver.insert(Reminders.CONTENT_URI, reminder)
    }

    private fun values(what: Appointment, calendar: OwnCalendar) = ContentValues().apply {
        val zone = zoneOf(what.allDay)
        put(Events.CALENDAR_ID, calendar.id)
        put(Events.TITLE, what.title)
        put(Events.DTSTART, millis(what.from, zone))
        put(Events.DTEND, millis(what.until, zone))
        put(Events.ALL_DAY, if (what.allDay) 1 else 0)
        put(Events.EVENT_TIMEZONE, if (what.allDay) "UTC" else zone.id)
    }

    private fun appointment(row: Cursor): Appointment {
        val allDay = row.getInt(3) == 1
        return Appointment(row.getString(0)?.ifBlank { null } ?: "Busy", time(row.getLong(1), allDay), time(row.getLong(2), allDay), allDay, row.getString(4).orEmpty())
    }

    private fun <T> rows(cursor: Cursor, read: (Cursor) -> T): List<T> = generateSequence { if (cursor.moveToNext()) read(cursor) else null }.toList()

    private fun time(millis: Long, allDay: Boolean) = LocalDateTime.ofInstant(Instant.ofEpochMilli(millis), zoneOf(allDay))

    private fun millis(time: LocalDateTime, zone: ZoneId = ZoneId.systemDefault()) = time.atZone(zone).toInstant().toEpochMilli()

    /** Android keeps whole days in UTC, wherever the phone is. */
    private fun zoneOf(allDay: Boolean): ZoneId = if (allDay) ZoneOffset.UTC else ZoneId.systemDefault()

    private fun <T> allowed(block: () -> T): T = try {
        block()
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not use your calendar yet. Allow it in Settings, Phone access.", cause = refused)
    }

    private companion object {
        val COLUMNS = arrayOf(Instances.TITLE, Instances.BEGIN, Instances.END, Instances.ALL_DAY, Instances.EVENT_LOCATION)
    }
}

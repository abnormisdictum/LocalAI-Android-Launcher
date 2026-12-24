package launcher.contracts

import java.time.LocalDate
import java.time.LocalDateTime

/** Something in the person's calendar, in the phone's own time. [until] is when it is over. */
data class Appointment(val title: String, val from: LocalDateTime, val until: LocalDateTime, val allDay: Boolean = false, val place: String = "")

/** A calendar on the phone that the person can write in. */
data class OwnCalendar(val id: Long, val name: String)

/** The days from [first] to [last], both included. */
data class Days(val first: LocalDate, val last: LocalDate = first)

package launcher.contracts

import java.time.LocalDate
import java.time.LocalDateTime

/** Something in the person's calendar, in the phone's own time. [until] is when it is over. */
data class Appointment(val title: String, val from: LocalDateTime, val until: LocalDateTime, val allDay: Boolean = false, val place: String = "")

/** A calendar on the phone, the [account] it is from, and the [source] that put it there, such as DAVx5. Without [synced], Android doesn't keep its events here. */
data class OwnCalendar(val id: Long, val name: String, val account: String = "", val synced: Boolean = true, val writable: Boolean = true, val source: String = "")

/** The days from [first] to [last], both included. */
data class Days(val first: LocalDate, val last: LocalDate = first)

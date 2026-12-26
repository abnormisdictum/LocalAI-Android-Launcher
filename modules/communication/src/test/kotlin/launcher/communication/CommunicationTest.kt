package launcher.communication

import kotlinx.coroutines.async
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import java.time.LocalDate
import java.util.Locale
import launcher.contracts.Action
import launcher.contracts.Appointment
import launcher.contracts.Card
import launcher.contracts.Days
import launcher.contracts.Person
import launcher.contracts.View
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class CommunicationTest {
    private val view = MutableStateFlow(View())
    private val communication = Communication(view)
    private val call = question(Action.Call(Person("Dad", "0147", "Mobile")))

    @Test fun `knows a yes, a no and neither`() {
        listOf("Yes.", "yeah", "Send it", "yes please", "OK, go ahead", "Call him").forEach { assertEquals(it, Said.YES, yesOrNo(it)) }
        listOf("No", "Don't send it", "don’t", "never mind", "yes, no wait", "cancel").forEach { assertEquals(it, Said.NO, yesOrNo(it)) }
        listOf("", "yes but tomorrow", "make it fifteen minutes", "it", "please", "the weather is nice").forEach { assertEquals(it, Said.UNCLEAR, yesOrNo(it)) }
    }

    @Test fun `knows which one is meant`() {
        val sams = listOf("Sam Okafor", "Sam Reyes", "Samira Lind")
        mapOf("the second one" to 1, "two" to 1, "number three" to 2, "Okafor" to 0, "Sam Reyes" to 1, "the first" to 0).forEach { (heard, at) -> assertEquals(heard, at, whichOne(heard, sams)) }
        listOf("Sam", "", "someone else").forEach { assertNull(it, whichOne(it, sams)) }
    }

    @Test fun `a tap answers the question`() = runTest {
        val answer = async { communication.confirm(call) }
        runCurrent()
        assertEquals("Call Dad?", (view.value.card as Card.Confirm).title)
        communication.answer(true)
        assertTrue(answer.await())
        assertNull(view.value.card)
    }

    @Test fun `a spoken no answers it too, and unclear words don't`() = runTest {
        val answer = async { communication.confirm(call) }
        runCurrent()
        assertFalse(communication.hear("what's the weather"))
        assertTrue(communication.hear("no"))
        assertFalse(answer.await())
    }

    @Test fun `a cancelled question leaves the screen`() = runTest {
        val answer = async { communication.confirm(call) }
        runCurrent()
        answer.cancel()
        runCurrent()
        assertNull(view.value.card)
        assertFalse(communication.hear("yes"))
    }

    @Test fun `a choice can be dropped`() = runTest {
        val answer = async { communication.choose(Card.Choose("Which?", listOf("A", "B"))) }
        runCurrent()
        communication.hear("never mind")
        assertNull(answer.await())
    }

    @Test fun `shows both languages of a translated message`() {
        val card = question(Action.SendText(Person("Lucía", "0118"), "Llego tarde.", "Spanish", "I'm late."))
        assertEquals(listOf("Lucía" to "Text message, 0118", "Will be sent, in Spanish" to "Llego tarde.", "What it says" to "I'm late."), card.details)
    }

    @Test fun `says lengths and sentences plainly`() {
        assertEquals("1 hour 30 minutes", length(5400))
        assertEquals("1 second", length(1))
        assertEquals(listOf("By 14 February.", "See the contract!", "Milk"), sentences("**By 14 February.** See [the contract](http://x)!\n\n- Milk\n---"))
    }

    @Test fun `gives the voice a short first piece`() {
        assertEquals(listOf("Tomorrow will be mostly sunny,", "with some rain, late in the evening.", "Take a coat, maybe."), spokenPieces("Tomorrow will be mostly sunny, with some rain, late in the evening. Take a coat, maybe."))
        assertEquals(listOf("Yes, it is open.", "Until 10:30."), spokenPieces("Yes, it is open. Until 10:30."))
        assertEquals(emptyList<String>(), spokenPieces(""))
    }

    @Test fun `tells what is on`() {
        Locale.setDefault(Locale.UK)
        val today = LocalDate.of(2026, 12, 24)
        val dentist = Appointment("Dentist", today.atTime(9, 0), today.atTime(9, 30), place = "High Street")
        val holiday = Appointment("Christmas", today.plusDays(1).atStartOfDay(), today.plusDays(2).atStartOfDay(), allDay = true)
        assertEquals("Today, Thursday 24 December:\n09:00 to 09:30, Dentist, High Street\nTomorrow, Friday 25 December:\nAll day, Christmas", agenda(listOf(dentist, holiday), Days(today, today.plusDays(1)), today))
        assertEquals("Tomorrow, Friday 25 December: nothing in your calendar.", agenda(emptyList(), Days(today.plusDays(1)), today))
    }
}

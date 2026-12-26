package launcher.security

import java.time.LocalDateTime
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.Appointment
import launcher.contracts.Person
import launcher.contracts.Verdict
import launcher.contracts.Whose
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SecurityTest {
    private val security = Security()
    private val dad = Person("Dad", "0147")

    private fun check(action: Action, locked: Boolean = false, words: Whose = Whose.OWN) = security.check(action, locked, words)

    @Test fun `opens apps and sets timers without asking`() {
        listOf(Action.OpenApp(App("a", "A")), Action.Timer(60), Action.Alarm(7, 0), Action.Torch(true), Action.Navigate("home")).forEach { assertEquals(Verdict.Go, check(it)) }
    }

    @Test fun `always asks before reaching someone or keeping something`() {
        listOf(Action.Call(dad), Action.SendText(dad, "Hi"), Action.WriteWhatsApp(dad, "Hi"), Action.Reply(Alert("Anna"), "Hi"), Action.Remember("x"), Action.AddAppointment(Appointment("x", LocalDateTime.MIN, LocalDateTime.MIN))).forEach { assertEquals(Verdict.Ask, check(it)) }
    }

    @Test fun `does nothing on a locked phone`() {
        assertTrue(check(Action.OpenApp(App("a", "A")), locked = true) is Verdict.No)
    }

    @Test fun `asks before anything leaves after reading other people's words`() {
        assertEquals(Verdict.Ask, check(Action.SearchWeb("secret"), words = Whose.PRIVATE))
        assertEquals(Verdict.Go, check(Action.Torch(true), words = Whose.PRIVATE))
        assertEquals(Whose.PRIVATE, security.wordsOf(Action.ReadNotifications()))
    }

    @Test fun `asks before an agent gets private words, and before its words lead anywhere`() {
        assertEquals(Verdict.Ask, check(Action.AskAgent("c", "secret"), words = Whose.PRIVATE))
        assertEquals(Verdict.Go, check(Action.AskAgent("c", "And tomorrow?"), words = security.wordsOf(Action.AskAgent("c", "Will it rain?"))))
        assertEquals(Verdict.Ask, check(Action.SearchWeb("secret"), words = Whose.STRANGE))
    }

    @Test fun `hides login codes`() {
        mapOf(
            "Your code is 482913." to "Your code is [code hidden].",
            "G-482913 is your Google verification code" to "[code hidden] is your Google verification code",
            "Messages, Bank, 5 minutes ago: Tu código es 482913" to "Messages, Bank, 5 minutes ago: Tu código es [code hidden]",
            "Login code: 482 913" to "Login code: [code hidden]",
            "Use A7K9Q2 as your one-time password" to "Use [code hidden] as your one-time password",
        ).forEach { (text, hidden) -> assertEquals(hidden, security.hideCodes(text)) }
    }

    @Test fun `leaves other messages as they are`() {
        listOf("See you at 1530 on platform 4", "Dinner is £1250 for the group", "Are you close?").forEach { assertEquals(it, security.hideCodes(it)) }
    }
}

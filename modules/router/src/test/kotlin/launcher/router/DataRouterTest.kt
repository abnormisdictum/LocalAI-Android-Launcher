package launcher.router

import kotlinx.coroutines.runBlocking
import launcher.contracts.Heard
import launcher.contracts.Message
import launcher.contracts.Mind
import launcher.contracts.PhoneUse
import launcher.contracts.Problem
import launcher.contracts.Sound
import launcher.contracts.Tool
import launcher.contracts.Use
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DataRouterTest {
    private class Fixed(private val words: () -> String) : Mind {
        override suspend fun answer(messages: List<Message>, tools: List<Tool>, onWords: (String) -> Unit) = error("not asked")
        override suspend fun hear(speech: Sound) = Heard(words())
        override suspend fun speak(text: String, onSound: (Sound) -> Unit) = error("not asked")
    }

    private val phone = Fixed { "phone" }
    private val away: () -> String = { throw Problem("away", unreachable = true) }

    private fun router(server: () -> String, phone: Mind? = this.phone, choice: PhoneUse = PhoneUse.WHEN_AWAY) = DataRouter(Fixed(server), { phone }, { choice })
    private fun DataRouter.hear(use: Use = Use.HEAR) = runBlocking { ask(use) { it.hear(Sound(FloatArray(0), 1)) }.text }

    @Test fun `asks the server first`() = assertEquals("server", router({ "server" }).hear())

    @Test fun `asks the phone when the server is away`() = assertEquals("phone", router(away).hear())

    @Test fun `asks only the phone when the person wants that`() = assertEquals("phone", router({ error("asked") }, choice = PhoneUse.ALWAYS).hear())

    @Test fun `asks the server for what the phone has no model for`() = assertEquals("server", router({ "server" }, phone = null, choice = PhoneUse.ALWAYS).hear())

    @Test fun `never asks the phone when the person doesn't want that`() {
        assertThrows(Problem::class.java) { router(away, choice = PhoneUse.NEVER).hear() }
    }

    @Test fun `each use has its own choice`() {
        val router = DataRouter(Fixed { "server" }, { phone }) { if (it == Use.HEAR) PhoneUse.ALWAYS else PhoneUse.NEVER }
        assertEquals(listOf("server", "phone", "server"), Use.entries.map { router.hear(it) })
    }

    @Test fun `says so when the phone has no models`() {
        assertThrows(Problem::class.java) { router(away, phone = null).hear() }
    }

    @Test fun `a refusal is not a reason to ask the phone`() {
        assertThrows(Problem::class.java) { router({ throw Problem("no") }).hear() }
    }

    @Test fun `doesn't wait for the server again right after it was away, for the same use`() {
        var asked = 0
        val router = router({ asked++; away() })
        repeat(3) { router.hear() }
        assertEquals(1, asked)
        router.hear(Use.SPEAK)
        assertEquals(2, asked)
    }
}

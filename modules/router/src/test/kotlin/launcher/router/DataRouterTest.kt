package launcher.router

import kotlinx.coroutines.runBlocking
import launcher.contracts.Heard
import launcher.contracts.Message
import launcher.contracts.Mind
import launcher.contracts.Problem
import launcher.contracts.Sound
import launcher.contracts.Tool
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Test

class DataRouterTest {
    private class Fixed(private val words: () -> String) : Mind {
        override suspend fun answer(messages: List<Message>, tools: List<Tool>, onWords: (String) -> Unit) = error("not asked")
        override suspend fun hear(speech: Sound) = Heard(words())
        override suspend fun speak(text: String) = error("not asked")
    }

    private fun ask(server: () -> String, phone: Mind?) = runBlocking { DataRouter(Fixed(server)) { phone }.ask { it.hear(Sound(FloatArray(0), 1)) }.text }

    @Test fun `asks the server first`() = assertEquals("server", ask({ "server" }, Fixed { "phone" }))

    @Test fun `asks the phone when the server is away`() = assertEquals("phone", ask({ throw Problem("away", unreachable = true) }, Fixed { "phone" }))

    @Test fun `says so when the phone has no models`() {
        assertThrows(Problem::class.java) { ask({ throw Problem("away", unreachable = true) }, null) }
    }

    @Test fun `a refusal is not a reason to ask the phone`() {
        assertThrows(Problem::class.java) { ask({ throw Problem("no") }, Fixed { "phone" }) }
    }
}

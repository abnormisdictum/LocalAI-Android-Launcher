package launcher.backend

import launcher.contracts.Tool
import launcher.contracts.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class PhoneWordsTest {
    private val call = """PHONE {"tool":"send_message","values":{"person":"Dad","message":"I'm {late}"}}"""

    @Test fun `tells an agent what the phone can do`() {
        val briefing = phoneBriefing(listOf(Tool("call", "Call someone.", mapOf("person" to "A name", "why" to "A reason"), setOf("why"))), "Be brief.")
        assertTrue("""- call: Call someone. "person": A name. "why" (optional): A reason.""" in briefing)
        assertTrue("Be brief." in briefing && briefing.endsWith("The user says:\n"))
    }

    @Test fun `finds what an agent wants from the phone`() {
        val wanted = ToolCall("PHONE", "send_message", mapOf("person" to "Dad", "message" to "I'm {late}"))
        listOf(call, "Sure.\n$call", "```\n$call\n```", "**$call").forEach { assertEquals(it, wanted, phoneCall(it)) }
        listOf("Your PHONE is fine.", "PHONE {broken", "").forEach { assertNull(it, phoneCall(it)) }
    }

    @Test fun `never shows such a line, also while it is written`() {
        val answer = "Sure.\n$call"
        (6..answer.length).forEach { assertEquals("Sure.", withoutPhoneCall(answer.take(it))) }
        assertEquals("Your PHONE is on", withoutPhoneCall("Your PHONE is on"))
    }
}

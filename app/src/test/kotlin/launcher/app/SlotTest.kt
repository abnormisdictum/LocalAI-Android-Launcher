package launcher.app

import launcher.contracts.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], application = android.app.Application::class)
class SlotTest {
    private var made = 0
    private var changes = 0
    private var notes = 0
    private val slot = Slot("Test", { changes++ }, { _, _ -> notes++ }) { ++made }

    private fun fail() = assertThrows(Problem::class.java) { slot.use { error("fault") } }

    @Test fun `makes the module afresh after a fault`() {
        assertEquals(1, slot.use { it })
        fail()
        assertEquals(2, slot.use { it })
        assertEquals(1, notes)
    }

    @Test fun `gives up after three restarts, until the person tries again`() {
        repeat(4) { fail() }
        assertTrue(slot.broken)
        assertEquals(4, made)
        fail()
        assertEquals(4, made)
        slot.tryAgain()
        assertFalse(slot.broken)
        assertEquals(5, slot.use { it })
        assertEquals(2, changes)
    }

    @Test fun `what can happen in normal use is no fault`() {
        repeat(5) { assertThrows(Problem::class.java) { slot.use { throw Problem("No signal") } } }
        assertFalse(slot.broken)
        assertEquals(1, made)
    }
}

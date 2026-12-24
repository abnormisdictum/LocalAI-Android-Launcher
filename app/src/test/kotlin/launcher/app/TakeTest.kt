package launcher.app

import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.test.UnconfinedTestDispatcher
import kotlinx.coroutines.test.runTest
import launcher.contracts.Pause
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

@OptIn(ExperimentalCoroutinesApi::class)
class TakeTest {
    private val made = mutableListOf<Int>()
    private val here = CoroutineScope(UnconfinedTestDispatcher())

    /** Its text is how many pieces of sound it was made from. */
    private fun take(pause: Pause = Pause.NORMAL) = Take(pause, here) { sound -> made += sound.size; "${sound.size}" }

    private fun Take.add(speaking: Boolean, times: Int): Boolean = (1..times).map { add(floatArrayOf(0f), speaking) }.last()

    @Test fun `the text is made at the first silence, and is there at the end`() = runTest {
        val take = take()
        take.add(speaking = false, times = 20)
        take.add(speaking = true, times = 10)
        assertEquals(emptyList<Int>(), made)
        assertTrue(take.add(speaking = false, times = 1))
        assertEquals(listOf(16), made) // half a second before the speech comes along
        assertTrue(take.add(speaking = false, times = 4))
        assertFalse(take.add(speaking = false, times = 1))
        assertEquals("16", take.end()!!.await())
        assertEquals(1, made.size)
    }

    @Test fun `who goes on talking is heard to the end`() = runTest {
        var dropped = false
        val take = Take(Pause.NORMAL, here) { sound -> if (sound.size < 10) try { awaitCancellation() } finally { dropped = true } else "${sound.size}" }
        take.add(speaking = true, times = 5)
        take.add(speaking = false, times = 3)
        assertFalse(dropped)
        take.add(speaking = true, times = 5)
        assertTrue(dropped)
        take.add(speaking = false, times = 6)
        assertEquals("14", take.end()!!.await())
    }

    @Test fun `ends after the silence that the person chose`() {
        assertEquals(listOf(3, 6, 15), Pause.entries.map { pause -> take(pause).run { add(speaking = true, times = 5); (1..99).first { !add(speaking = false, times = 1) } } })
    }

    @Test fun `the person can end it while talking, and silence is nothing`() = runTest {
        assertEquals("5", take().apply { add(speaking = true, times = 5) }.end()!!.await())
        val silent = take()
        assertEquals(80, (1..99).first { !silent.add(speaking = false, times = 1) })
        assertNull(silent.end())
    }
}

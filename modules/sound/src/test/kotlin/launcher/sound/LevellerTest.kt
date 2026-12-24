package launcher.sound

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LevellerTest {
    private fun tone(loudness: Float) = FloatArray(1600) { i -> if (i % 2 == 0) loudness else -loudness }

    @Test fun `a faint voice becomes as loud as a normal one`() {
        val leveller = Leveller()
        leveller.level(tone(0.002f))
        assertEquals(0.07f, loudness(leveller.level(tone(0.002f))), 0.001f)
    }

    @Test fun `silence stays silent, and nothing gets too loud`() {
        val leveller = Leveller()
        repeat(50) { assertEquals(0f, loudness(leveller.level(tone(0f))), 0f) }
        assertTrue(leveller.level(tone(1f)).all { it in -1f..1f })
    }

    @Test fun `a soft voice is heard again soon after a bang`() {
        val leveller = Leveller()
        leveller.level(tone(0.5f))
        repeat(60) { leveller.level(tone(0.01f)) }
        assertEquals(0.07f, loudness(leveller.level(tone(0.01f))), 0.001f)
    }
}

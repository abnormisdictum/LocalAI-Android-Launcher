package launcher.sound

import org.junit.Assert.assertEquals
import org.junit.Test

class LoudnessTest {
    @Test fun `goes from silence to full`() {
        assertEquals(0f, loudness(FloatArray(0)), 0f)
        assertEquals(0f, loudness(FloatArray(10)), 0f)
        assertEquals(1f, loudness(floatArrayOf(1f, -1f)), 0.001f)
    }
}

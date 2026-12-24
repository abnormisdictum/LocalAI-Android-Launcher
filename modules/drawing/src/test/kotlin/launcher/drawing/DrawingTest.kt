package launcher.drawing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import launcher.contracts.App
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DrawingTest {
    private fun contrast(one: Color, other: Color): Float = listOf(one.luminance(), other.luminance()).sorted().let { (dark, light) -> (light + 0.05f) / (dark + 0.05f) }

    @Test fun `every theme can be read`() {
        listOf(LIGHT, DARK, BLACK, HIGH_CONTRAST).forEach { theme ->
            listOf(theme.ink to theme.ground, theme.ink to theme.surface, theme.soft to theme.ground, theme.soft to theme.surface, theme.accent to theme.ground, theme.onAccent to theme.accent)
                .forEach { (words, ground) -> assertTrue("$theme $words on $ground is ${contrast(words, ground)}", contrast(words, ground) >= 4.5f) }
        }
        assertTrue(contrast(HIGH_CONTRAST.accent, HIGH_CONTRAST.ground) >= 7f)
    }

    @Test fun `search puts names that start with it first`() {
        val apps = listOf(App("1", "Bandcamp"), App("2", "Camera"), App("3", "My Camera"), App("4", "Maps"))
        assertEquals(listOf("Camera", "My Camera", "Bandcamp"), searched(apps, "cam").map(App::label))
        assertEquals(4, searched(apps, " ").size)
    }
}

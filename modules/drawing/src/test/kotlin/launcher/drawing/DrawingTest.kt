package launcher.drawing

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.luminance
import launcher.contracts.App
import launcher.contracts.PlacedWidget
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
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

    @Test fun `puts apps under their first letter`() {
        val apps = listOf(App("1", "7 Minutes"), App("2", "\u00c9tude"), App("3", "maps"), App("4", "Music"))
        assertEquals(mapOf("#" to listOf("7 Minutes"), "\u00c9" to listOf("\u00c9tude"), "M" to listOf("maps", "Music")), byLetter(apps).mapValues { (_, some) -> some.map(App::label) })
    }

    @Test fun `the voice line shows an ordinary voice clearly, and a quiet room hardly`() {
        assertEquals(0f, level(0f), 0f)
        assertTrue(level(0.004f) < 0.1f)
        assertTrue(level(0.04f) > 0.6f)
        assertEquals(1f, level(0.5f), 0f)
    }

    @Test fun `takes wake words that the model can hear`() {
        listOf("Hey Luna", "O'Brien", "Lucía").forEach { assertTrue(it, fits(it)) }
        listOf("", "Hey", "Hal 9000", "Hey_Luna").forEach { assertFalse(it, fits(it)) }
    }

    @Test fun `moves a widget up`() {
        val widgets = listOf("a", "b", "c").mapIndexed { id, name -> PlacedWidget(id, name, 100) }
        assertEquals("acb", widgets.movedUp(2).joinToString("") { it.name })
    }

    @Test fun `adds an example wish once`() {
        assertEquals("Be brief.\nBe kind.", added("Be brief.", "Be kind."))
        assertEquals("Be brief.", added("Be brief.", "Be brief."))
    }
}

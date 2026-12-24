package launcher.settings

import android.content.Context
import launcher.contracts.Choices
import launcher.contracts.DrawerStyle
import launcher.contracts.Pause
import launcher.contracts.PhoneUse
import launcher.contracts.PlacedWidget
import launcher.contracts.Server
import launcher.contracts.Theme
import launcher.contracts.Wake
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class SettingsTest {
    private val store = RuntimeEnvironment.getApplication().getSharedPreferences("test", Context.MODE_PRIVATE)
    private val settings = SettingsHandler(store, String::reversed, String::reversed)

    @Test fun `starts with nothing chosen`() = assertEquals(Choices(), settings.read())

    @Test fun `keeps every choice`() {
        val choices = Choices(Server("https://ai", "secret", true), "a", "b", "c", "d", speakReplies = false, tapOnly = true, Theme.BLACK, listOf("x.y", "z"), setUp = true, "p1", PhoneUse.ALWAYS, anyNetwork = true, DrawerStyle.GRID, "Be brief.\nCall me Sam.", listOf(PlacedWidget(7, "Clock: Big clock", 120), PlacedWidget(9, "Notes", 60)), Wake.ALWAYS, "Okay Launcher", Pause.LONG, keepListening = true)
        settings.write(choices)
        assertEquals(choices, settings.read())
    }

    @Test fun `never writes the key as it is`() {
        settings.write(Choices(Server("https://ai", "secret")))
        assertFalse(store.all.values.any { "secret" in it.toString() })
    }

    @Test fun `a key that can't be read is asked for again`() {
        settings.write(Choices(Server("https://ai", "secret")))
        assertEquals(Server("https://ai", ""), SettingsHandler(store, { it }, { error("gone") }).read().server)
    }
}

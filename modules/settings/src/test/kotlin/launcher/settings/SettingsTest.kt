package launcher.settings

import android.content.Context
import launcher.contracts.Agent
import launcher.contracts.Choices
import launcher.contracts.DrawerStyle
import launcher.contracts.Pause
import launcher.contracts.PhoneUse
import launcher.contracts.PlacedWidget
import launcher.contracts.Server
import launcher.contracts.Theme
import launcher.contracts.Use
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
        val choices = Choices(Server("https://ai", "secret", true), "a", "b", "c", "d", speakReplies = false, tapOnly = true, Theme.BLACK, listOf("x.y", "z"), setUp = true, "p1", mapOf(Use.CHAT to PhoneUse.ALWAYS, Use.HEAR to PhoneUse.WHEN_AWAY, Use.SPEAK to PhoneUse.NEVER), anyNetwork = true, DrawerStyle.GRID, "Be brief.\nCall me Sam.", listOf(PlacedWidget(7, "Clock: Big clock", 120), PlacedWidget(9, "Notes", 60)), Wake.ALWAYS, "Okay Launcher", Pause.LONG, keepListening = true, chatMinutes = 90, saveCommands = true, calendarsOff = setOf(3, 12), calendarToFill = 7, agent = Agent("a1", "Home helper", "p2"), agentChat = "c9", agentChatAt = 5, verbose = true)
        settings.write(choices)
        assertEquals(choices, settings.read())
    }

    @Test fun `the one choice of earlier versions counts for each use until it has its own`() {
        store.edit().putString("phoneUse", "ALWAYS").commit()
        assertEquals(Use.entries.associateWith { PhoneUse.ALWAYS }, settings.read().phoneUse)
        settings.write(settings.read().run { copy(phoneUse = phoneUse + (Use.HEAR to PhoneUse.NEVER)) })
        assertEquals(mapOf(Use.CHAT to PhoneUse.ALWAYS, Use.HEAR to PhoneUse.NEVER, Use.SPEAK to PhoneUse.ALWAYS), settings.read().phoneUse)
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

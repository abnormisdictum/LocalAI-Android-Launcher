package launcher.catalogue

import java.time.LocalDate
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.Appointment
import launcher.contracts.Days
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Shortcut
import launcher.contracts.Theme
import launcher.contracts.ToolCall
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Test

class CatalogueTest {
    private val maps = App("com.google.android.apps.maps", "Maps")
    private val spotify = App("com.spotify.music", "Spotify")
    private val notes = App("org.notes", "Simple Notes")
    private val apps = listOf(maps, spotify, notes, App("org.clock", "Clock"))
    private var agent = ""
    private val catalogue = Catalogue({ apps }, { LocalDate.of(2026, 12, 24) }, { agent }, { listOf(Shortcut(notes, "new", "New note"), Shortcut(spotify, "find", "Search")) })

    private fun said(expected: Action?, vararg words: String) = words.forEach { assertEquals(it, expected, catalogue.command(it)) }

    @Test fun `understands timers`() {
        said(Action.Timer(540), "Set a timer for nine minutes", "set a 9 minute timer", "Timer for 9 minutes.")
        said(Action.Timer(540, "Pasta"), "Set a timer for the pasta, nine minutes")
        said(Action.Timer(5400), "set a timer for an hour and a half", "set a timer for 1 hour 30 minutes")
        said(Action.Timer(1800), "set a timer for half an hour")
        said(Action.Timer(1500), "Set a twenty-five minute timer")
        said(null, "cancel the timer", "set a timer")
    }

    @Test fun `understands alarms`() {
        said(Action.Alarm(7, 30), "Set an alarm for 7:30", "wake me up at seven thirty", "set an alarm for 7.30 am")
        said(Action.Alarm(18, 0), "set an alarm for 6 pm")
        said(null, "wake me up at 7 tomorrow", "set an alarm for 7 on Monday")
    }

    @Test fun `understands messages`() {
        said(Action.SendText(Person("Sam"), "I'm running ten minutes late"), "Text Sam that I’m running ten minutes late", "send a text to Sam saying I'm running ten minutes late.")
        said(Action.SendText(Person("Lucía"), "I'm late", "Spanish"), "Text Lucía in Spanish that I'm late")
        said(Action.WriteWhatsApp(Person("Sam Okafor"), "On my way"), "WhatsApp Sam Okafor: on my way")
        said(null, "text Sam")
    }

    @Test fun `understands calls, apps, places and music`() {
        said(Action.Call(Person("Dad")), "Call Dad", "ring Dad!")
        said(Action.OpenApp(notes), "open simple notes", "Open the notes app", "launch simplenotes")
        said(Action.Navigate("home"), "take me home")
        said(Action.Navigate("Kings Cross"), "Navigate to Kings Cross")
        said(Action.Play("something calm"), "Play something calm")
        said(Action.Play("Nina Simone", spotify), "play Nina Simone on Spotify")
        said(null, "open the thing I used yesterday", "take me home, and play something calm")
    }

    @Test fun `understands the phone's settings`() {
        said(Action.OpenSettings(SettingsPage.WIFI), "turn off the wifi", "Turn Wi-Fi off", "open wifi settings")
        said(Action.Torch(true), "torch on", "turn on the flashlight")
        said(Action.Torch(false), "turn the torch off")
        said(Action.Volume(40), "set the volume to forty percent", "volume 40")
        said(Action.UseTheme(Theme.DARK), "switch to dark", "Switch to dark mode")
    }

    @Test fun `understands questions about the calendar`() {
        val today = LocalDate.of(2026, 12, 24)
        said(Action.ReadCalendar(Days(today)), "What's on my calendar?", "what's on today", "Read my agenda")
        said(Action.ReadCalendar(Days(today.plusDays(1))), "What's on tomorrow?", "what do I have tomorrow", "show me my calendar for tomorrow", "Am I free on Friday?")
        said(Action.ReadCalendar(Days(today, today.plusDays(3))), "What's on this week?")
        said(null, "what's on TV tonight", "what's on tomorrow and who is coming", "what do I have to pay")
    }

    @Test fun `understands notifications`() {
        said(Action.ReadNotifications(), "Read my notifications", "Do I have any new notifications?", "what are my notifications", "Any notifications?")
        said(Action.ReadNotifications("WhatsApp"), "Show me my notifications from WhatsApp")
        said(Action.ClearNotifications(), "Clear all my notifications", "dismiss notifications")
        said(Action.Reply(Alert("Anna"), "On my way"), "Reply to Anna: on my way", "reply to Anna that on my way", "Reply to Anna with on my way")
        said(Action.Reply(Alert("Anna"), "On my way", "Spanish"), "Reply to Anna in Spanish: on my way")
        said(null, "read my notifications and call Dad", "turn off notifications", "what is a notification")
    }

    @Test fun `reads days as people say them`() {
        val today = LocalDate.of(2026, 12, 24)
        mapOf("Thursday" to "2026-12-24", "next Thursday" to "2026-12-31", "the day after tomorrow" to "2026-12-26", "2026-12-27" to "2026-12-27", "3 March" to "2027-03-03", "March 3rd, 2028" to "2028-03-03", "the 31st of December" to "2026-12-31")
            .forEach { (said, date) -> assertEquals(said, LocalDate.parse(date), day(said, today)) }
        listOf("someday", "31 February", "the 99th", "").forEach { assertNull(it, day(it, today)) }
        assertEquals(Days(LocalDate.of(2026, 12, 28), LocalDate.of(2027, 1, 3)), days("next week", today))
        assertEquals(Days(LocalDate.of(2026, 12, 26), LocalDate.of(2026, 12, 27)), days("this weekend", today))
    }

    @Test fun `makes appointments`() {
        fun add(vararg values: Pair<String, String>) = (catalogue.action(ToolCall("1", "add_to_calendar", mapOf("title" to "Dentist", *values))) as Action.AddAppointment).what
        val day = LocalDate.of(2026, 12, 25)
        assertEquals(Appointment("Dentist", day.atTime(15, 30), day.atTime(16, 30)), add("day" to "tomorrow", "time" to "3:30 pm"))
        assertEquals(Appointment("Dentist", day.atTime(23, 30), day.plusDays(1).atTime(0, 15)), add("day" to "Friday", "time" to "23:30", "length" to "45 minutes"))
        assertEquals(Appointment("Dentist", day.atStartOfDay(), day.plusDays(1).atStartOfDay(), allDay = true), add("day" to "2026-12-25"))
        assertThrows(Problem::class.java) { add("day" to "soon") }
        assertThrows(Problem::class.java) { add("day" to "tomorrow", "time" to "later") }
    }

    @Test fun `understands translations`() {
        said(Action.Translate("where is the pharmacy", "Spanish"), "How do I say ‘where is the pharmacy’ in Spanish?".replace('‘', '\'').replace('’', '\''), "translate where is the pharmacy into spanish")
    }

    @Test fun `leaves questions to the AI`() = said(null, "When is the boiler service due?", "What can I cook tonight?", "tell me a story", "Call me an optimist and explain why")

    @Test fun `turns tool calls into actions and checks their values`() {
        fun action(tool: String, vararg values: Pair<String, String>) = catalogue.action(ToolCall("1", tool, mapOf(*values)))
        assertEquals(Action.Timer(60, "Tea"), action("set_timer", "length" to "60", "label" to "Tea"))
        assertEquals(Action.Timer(720), action("set_timer", "length" to "twelve minutes"))
        assertEquals(Action.Alarm(6, 45), action("set_alarm", "time" to "a quarter to seven"))
        assertEquals(Action.Alarm(18, 30), action("set_alarm", "time" to "half past six pm"))
        assertEquals(Action.Alarm(12, 50), action("set_alarm", "time" to "ten to one"))
        assertEquals(Action.SendText(Person("Sam"), "Hi"), action("send_message", "person" to "Sam", "message" to "Hi", "language" to "English"))
        assertEquals(Action.OpenShortcut(Shortcut(notes, "new", "New note")), action("run_app_action", "id" to "org.notes/new"))
        assertEquals(Action.OpenSettings(SettingsPage.BLUETOOTH), action("phone_setting", "setting" to "bluetooth", "value" to "on"))
        assertThrows(Problem::class.java) { action("set_timer", "length" to "-5") }
        assertEquals(Action.Volume(20), action("phone_setting", "setting" to "sound", "value" to "20"))
        assertThrows(Problem::class.java) { action("call") }
        assertThrows(Problem::class.java) { action("open_app", "app" to "Nothing like it") }
        assertThrows(Problem::class.java) { action("run_app_action", "id" to "intent://evil") }
        assertThrows(Problem::class.java) { action("delete_everything") }
    }

    @Test fun `offers the agent only when one is chosen`() {
        assertTrue(catalogue.tools(small = true).none { it.name == "ask_agent" })
        agent = "Home helper"
        listOf(true, false).forEach { small -> assertTrue("Home helper" in catalogue.tools(small).single { it.name == "ask_agent" }.about) }
        assertEquals(Action.AskAgent("Rain?"), catalogue.action(ToolCall("1", "ask_agent", mapOf("question" to "Rain?"))))
    }

    @Test fun `every tool names only its own inputs as optional`() = catalogue.tools(small = false).forEach { assertTrue(it.name, it.inputs.keys.containsAll(it.optional)) }

    @Test fun `finds app actions`() {
        assertEquals("org.notes/new: New note (Simple Notes)", catalogue.find("make a new note"))
        assertTrue("No app action" in catalogue.find("xyz"))
    }

    @Test fun `makes links, with what was said kept inside them`() {
        assertEquals("google.navigation:q=a%26mode%3Dw", catalogue.link(Action.Navigate("a&mode=w"))!!.address)
        val link = catalogue.link(Action.WriteWhatsApp(Person("Sam", "+44 7700 900162"), "Hi & bye"))!!
        assertEquals("https://wa.me/447700900162?text=Hi%20%26%20bye com.whatsapp", "${link.address} ${link.app}")
        assertThrows(Problem::class.java) { catalogue.link(Action.WriteWhatsApp(Person("Sam", "07700 900162"), "Hi")) }
        assertNull(catalogue.link(Action.Torch(true)))
    }
}

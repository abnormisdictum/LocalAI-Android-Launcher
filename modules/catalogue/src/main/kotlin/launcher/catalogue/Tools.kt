package launcher.catalogue

import java.time.LocalDate
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.Appointment
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Shortcut
import launcher.contracts.Tool
import launcher.contracts.ToolCall

/** What the AI model may ask for: a short fixed list, so that small models choose well. App actions are found first, then run. */
internal class Tools(private val apps: () -> List<App>, private val shortcuts: () -> List<Shortcut>, private val today: () -> LocalDate) {

    /** One tool, and how its values become an action. */
    private class Offer(val tool: Tool, val action: (Map<String, String>) -> Action)

    private val offers = listOf(
        Offer(Tool("call", "Call someone. The user is asked first.", mapOf("person" to "A name from the contacts, or a number"))) { Action.Call(person(it)) },
        Offer(
            Tool(
                "send_message", "Send a text message, or fill in a WhatsApp message. The user is asked first.",
                mapOf("person" to "A name from the contacts, or a number", "message" to "The exact words to send, in the user's language", "language" to "Only when the user wants it sent in another language: that language, in English", "app" to "sms or whatsapp"),
                setOf("language", "app"),
            ),
            ::message,
        ),
        Offer(Tool("open_app", "Open an app.", mapOf("app" to "The app's name"))) { Action.OpenApp(app(need(it, "app"))) },
        Offer(Tool("find_app_actions", "Find what installed apps can do, such as a new note or a playlist. Then use run_app_action.", mapOf("words" to "The app's name or what to do"))) { Action.FindAppActions(need(it, "words")) },
        Offer(Tool("run_app_action", "Run an action that find_app_actions found.", mapOf("id" to "Its id"))) { Action.OpenShortcut(shortcut(need(it, "id"))) },
        Offer(Tool("set_timer", "Start a timer.", mapOf("length" to "How long, as the user said it, such as 90 seconds or 12 minutes", "label" to "What it is for"), setOf("label"))) { Action.Timer(length(it), it["label"].orEmpty()) },
        Offer(Tool("set_alarm", "Set an alarm for the next time it is this time of day.", mapOf("time" to "The time as the user said it, such as 7:30 pm or a quarter to seven", "label" to "What it is for"), setOf("label")), ::alarm),
        Offer(Tool("navigate", "Show the way to a place in the maps app.", mapOf("place" to "An address or place name; home for the user's home"))) { Action.Navigate(need(it, "place")) },
        Offer(Tool("play", "Play music.", mapOf("what" to "A song, artist or mood", "app" to "The music app, when the user names one"), setOf("app"))) { values -> Action.Play(need(values, "what"), values["app"]?.ifBlank { null }?.let(::app)) },
        Offer(Tool("search_web", "Open a web search in the user's browser. Only when the user asks for the browser or for a web search: you don't see the results. Answer questions yourself.", mapOf("words" to "What to search for"))) { Action.SearchWeb(need(it, "words")) },
        Offer(Tool("search_knowledge", "Search the user's own documents. Use it for questions about their life, home and papers.", mapOf("words" to "What to look for"))) { Action.SearchKnowledge(need(it, "words")) },
        Offer(Tool("translate", "Translate text and show it to the user.", mapOf("text" to "The text", "language" to "The language to translate into, in English"))) { Action.Translate(need(it, "text"), need(it, "language")) },
        Offer(Tool("read_messages", "Read the latest text messages (SMS).", mapOf("person" to "Only those from this person"), setOf("person"))) { Action.ReadTexts(it["person"].orEmpty()) },
        Offer(Tool("read_notifications", "Read what came in from all apps, such as WhatsApp and mail.")) { Action.ReadNotifications() },
        Offer(Tool("clear_notifications", "Clear all notifications that wait on the phone.")) { Action.ClearNotifications() },
        Offer(Tool("reply_to_notification", "Reply to a message that read_notifications showed. The user is asked first.", mapOf("person" to "Who wrote it", "message" to "The exact words to send, in the user's language", "language" to "Only when the user wants it sent in another language: that language, in English"), setOf("language"))) { Action.Reply(Alert(need(it, "person")), need(it, "message"), language(it)) },
        Offer(Tool("missed_calls", "List the calls the user missed lately.")) { Action.MissedCalls },
        Offer(Tool("read_calendar", "See what is in the user's calendar.", mapOf("days" to "Such as today, tomorrow, friday, this week, next week or 2026-12-27"))) { Action.ReadCalendar(days(need(it, "days"), today()) ?: throw Problem("days must look like tomorrow, this week or 2026-12-27.")) },
        Offer(
            Tool("add_to_calendar", "Put an appointment into the user's calendar. The user is asked first.", mapOf("title" to "What it is, with the place if the user said one", "day" to "Such as tomorrow, friday, 3 march or 2026-12-27", "time" to "When it starts, such as 3:30 pm. Leave it out for a whole day", "length" to "How long, such as 30 minutes. An hour if the user didn't say"), setOf("time", "length")),
            ::appointment,
        ),
        Offer(Tool("remember", "Remember something about the user for later chats. The user is asked first.", mapOf("note" to "One short sentence"))) { Action.Remember(need(it, "note")) },
        Offer(
            Tool("phone_setting", "Change a phone setting, or open its page when apps can't change it.", mapOf("setting" to "volume, brightness, torch, " + SettingsPage.entries.joinToString { it.name.lowercase() }, "value" to "0 to 100 for volume and brightness; on or off for torch"), setOf("value")),
            ::setting,
        ),
    )

    private val agents = Offer(agentTool("")) { Action.AskAgent(need(it, "question")) }

    val all: List<Tool> = offers.map(Offer::tool)

    /** The few that a small model on the phone chooses well from, and that need no server. */
    val few: List<Tool> = all.filter { it.name in FEW }

    /** The action that [call] asks for; a [Problem] tells the model what is wrong with it. */
    fun action(call: ToolCall): Action = ((offers + agents).find { it.tool.name == call.tool } ?: throw Problem("There is no tool ${call.tool}.")).action(call.values)

    private fun message(values: Map<String, String>): Action {
        return if (values["app"].equals("whatsapp", ignoreCase = true)) Action.WriteWhatsApp(person(values), need(values, "message"), language(values))
        else Action.SendText(person(values), need(values, "message"), language(values))
    }

    private fun language(values: Map<String, String>) = values["language"].orEmpty().trim().takeUnless { it.equals("English", ignoreCase = true) }.orEmpty()

    /** A bare number is in seconds. */
    private fun length(values: Map<String, String>) = need(values, "length").let { seconds(it) ?: it.toIntOrNull() }?.takeIf { it in 1..86_400 } ?: throw Problem("length must look like 12 minutes.")

    private fun alarm(values: Map<String, String>): Action {
        val (hour, minute) = timeOfDay(need(values, "time")) ?: throw Problem("time must look like 07:30.")
        return Action.Alarm(hour, minute, values["label"].orEmpty())
    }

    private fun appointment(values: Map<String, String>): Action {
        val day = day(need(values, "day"), today()) ?: throw Problem("day must look like tomorrow, friday or 2026-12-27.")
        val time = values["time"]?.ifBlank { null }?.let { timeOfDay(it) ?: throw Problem("time must look like 3:30 pm.") }
        val from = day.atTime(time?.first ?: 0, time?.second ?: 0)
        val until = if (time == null) from.plusDays(1) else from.plusSeconds((if (values["length"].isNullOrBlank()) 3600 else length(values)).toLong())
        return Action.AddAppointment(Appointment(need(values, "title"), from, until, allDay = time == null))
    }

    private fun setting(values: Map<String, String>): Action = when (val name = need(values, "setting").trim().lowercase()) {
        "volume" -> Action.Volume(number(values, "value", 0..100))
        "sound" -> if (values["value"]?.trimEnd('%')?.toIntOrNull() == null) Action.OpenSettings(SettingsPage.SOUND) else Action.Volume(number(values, "value", 0..100))
        "brightness" -> Action.Brightness(number(values, "value", 0..100))
        "torch" -> Action.Torch(!need(values, "value").equals("off", ignoreCase = true))
        else -> Action.OpenSettings(SettingsPage.entries.find { it.name.lowercase() == name } ?: throw Problem("There is no setting $name."))
    }

    private fun need(values: Map<String, String>, name: String) = values[name]?.trim()?.ifEmpty { null } ?: throw Problem("$name is missing.")

    private fun number(values: Map<String, String>, name: String, range: IntRange) =
        need(values, name).trimEnd('%').toDoubleOrNull()?.toInt()?.takeIf { it in range } ?: throw Problem("$name must be a number from ${range.first} to ${range.last}.")

    private fun person(values: Map<String, String>) = Person(need(values, "person"))

    private fun app(name: String) = bestNamed(name, apps(), App::label) ?: throw Problem("There is no app called $name on this phone.")

    private fun shortcut(id: String) = shortcuts().find { idOf(it) == id } ?: throw Problem("There is no app action $id. Use find_app_actions first.")

    private companion object {
        val FEW = setOf("call", "send_message", "open_app", "set_timer", "set_alarm", "navigate", "play", "read_messages", "read_notifications", "phone_setting", "read_calendar", "add_to_calendar")
    }
}

/** For asking the agent called [name], which the person made on the server. */
internal fun agentTool(name: String) = Tool("ask_agent", "Ask $name, the user's agent on their server, and get its answer. It can search the web and use the user's files, Knowledge and other tools there. Use it for questions about facts, news, weather, places or the user's files.", mapOf("question" to "The whole question, with all it needs to know: it doesn't see this chat"))

/** What the model calls a shortcut by. */
internal fun idOf(shortcut: Shortcut) = shortcut.app.id + "/" + shortcut.id

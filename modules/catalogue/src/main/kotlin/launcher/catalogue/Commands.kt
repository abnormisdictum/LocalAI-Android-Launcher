package launcher.catalogue

import java.time.LocalDate
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.App
import launcher.contracts.Person
import launcher.contracts.SettingsPage
import launcher.contracts.Theme

/**
 * Simple commands, understood by plain rules without any AI, so they work at once and without a
 * server. Each rule knows one kind of command and gives null for anything else.
 */
internal class Commands(private val apps: () -> List<App>, private val today: () -> LocalDate) {

    private val rules: List<(String) -> Action?> = listOf(::timer, ::alarm, ::text, ::call, ::theme, ::torch, ::volume, ::settings, ::missed, ::notifications, ::clear, ::reply, ::calendar, ::translate, ::navigate, ::play, ::open)

    fun read(said: String): Action? = rules.firstNotNullOfOrNull { rule -> rule(said.trim().trimEnd('.', '!', '?').replace('’', '\'')) }

    private fun timer(said: String): Action? {
        if (!Regex("(?i)^(set|start|make)?\\s*(a|an|the|my)?\\b.*\\btimer\\b.*").matches(said) || Regex("(?i)\\b(stop|cancel|how)\\b").containsMatchIn(said)) return null
        val label = Regex("(?i)\\bfor (?:the|my) ([^\\d,]+?)(?:,.*| for .*)?$").find(said)?.groupValues?.get(1).orEmpty()
        return seconds(said)?.let { Action.Timer(it, label.replaceFirstChar(Char::uppercase)) }
    }

    private fun alarm(said: String): Action? {
        val time = match(said, "(?:set (?:an|the|my) alarm (?:for|at)|wake me(?: up)? at) (.+)") ?: return null
        if (Regex("(?i)\\b(tomorrow|every|on|next|mon|tues|wednes|thurs|fri|satur|sun)").containsMatchIn(time)) return null
        return timeOfDay(time)?.let { (hour, minute) -> Action.Alarm(hour, minute) }
    }

    private fun text(said: String): Action? {
        val (app, name, language, message) = TEXT.matchEntire(said)?.destructured ?: return null
        val words = message.trim().replaceFirstChar(Char::uppercase)
        return if (app.equals("whatsapp", ignoreCase = true)) Action.WriteWhatsApp(Person(name), words, language) else Action.SendText(Person(name), words, language)
    }

    private fun call(said: String): Action? = single(said, "(?:call|phone|ring|dial) (.+)")?.let { Action.Call(Person(it)) }

    private fun theme(said: String): Action? {
        val name = match(said, "(?:switch|change|go) to (?:the )?(.+?)(?: theme| mode)?") ?: match(said, "use the (.+?) theme") ?: return null
        return THEMES[plain(name)]?.let(Action::UseTheme)
    }

    private fun torch(said: String): Action? = Regex("(?i)^(?:turn |switch )?(?:the )?(on |off )?(?:the )?(?:torch|flashlight)( on| off)?$").matchEntire(said)
        ?.let { found -> Action.Torch("off" !in found.groupValues[1].lowercase() + found.groupValues[2].lowercase()) }

    private fun volume(said: String): Action? = match(withDigits(said), "(?:set |turn )?(?:the )?volume (?:to |up to |down to )?(\\d{1,3})(?: ?%| percent)?")
        ?.toInt()?.takeIf { it <= 100 }?.let(Action::Volume)

    private fun settings(said: String): Action? {
        val page = match(said, "(?:open|show|go to) (?:the )?(.*?) ?settings") ?: match(said, "(?:turn|switch) (?:on|off) (?:the )?(.+)") ?: match(said, "(?:turn|switch) (?:the )?(.+) (?:on|off)") ?: return null
        return if (page.isEmpty()) Action.OpenSettings(SettingsPage.ALL) else PAGES[plain(page)]?.let(Action::OpenSettings)
    }

    private fun missed(said: String): Action? = Action.MissedCalls.takeIf { Regex("(?i)^(who called|any missed calls|(show |read )?(me )?(my )?missed calls)( me)?$").matches(said) }

    private fun notifications(said: String): Action? = NOTIFICATIONS.matchEntire(said)?.let { Action.ReadNotifications(it.groupValues[1]) }

    private fun clear(said: String): Action? = CLEAR.matchEntire(said)?.let { Action.ClearNotifications(it.groupValues[1]) }

    private fun reply(said: String): Action? = REPLY.matchEntire(said)?.destructured
        ?.let { (name, language, message) -> Action.Reply(Alert(name), message.trim().replaceFirstChar(Char::uppercase), language) }

    private fun calendar(said: String): Action? {
        val rest = CALENDAR.firstNotNullOfOrNull { it.matchEntire(said) }?.groupValues?.get(1)?.trim() ?: return null
        return days(rest.ifEmpty { "today" }, today())?.let(Action::ReadCalendar)
    }

    private fun translate(said: String): Action? = TRANSLATE.firstNotNullOfOrNull { it.matchEntire(said) }?.destructured
        ?.let { (words, language) -> Action.Translate(words.trim(' ', '\'', '"', '“', '”'), language.replaceFirstChar(Char::uppercase)) }

    private fun navigate(said: String): Action? = single(said, "(?:navigate to|take me to|directions to|take me) (.+)")?.let(Action::Navigate)

    private fun play(said: String): Action? {
        val what = single(said, "play (.+)") ?: return null
        val app = bestNamed(what.substringAfterLast(" on ", ""), apps(), App::label)
        return Action.Play(if (app == null) what else what.substringBeforeLast(" on "), app)
    }

    private fun open(said: String): Action? = single(said, "(?:open|launch|start) (?:the )?(.+?)(?: app)?")?.let { bestNamed(it, apps(), App::label) }?.let(Action::OpenApp)

    private fun match(said: String, pattern: String): String? = Regex("(?i)$pattern").matchEntire(said)?.groupValues?.get(1)

    /** Like [match], but null when more than one thing is asked for: that needs the AI. */
    private fun single(said: String, pattern: String): String? = match(said, pattern)?.takeUnless { Regex("(?i)\\b(and|then)\\b").containsMatchIn(it) }

    private companion object {
        val TEXT = Regex("(?i)(?:(?:send a )?(text|message|whatsapp)|tell)(?: message)?(?: to)? (.+?)(?: in ([A-Z]\\p{L}+))?(?: that |, ?|: ?| saying | to say )(.+)")
        val NOTIFICATIONS = Regex("(?i)(?:read|show|check|what are|do i have|have i got|any)(?: me)?(?: any)?(?: my| the)?(?: new| latest)? notifications(?: from (.+))?")
        val CLEAR = Regex("(?i)(?:clear|dismiss)(?: all)?(?: my| the)? notifications(?: from (.+))?")
        val REPLY = Regex("(?i)reply to (.+?)(?: in ([A-Z]\\p{L}+))?(?: that |, ?|: ?| saying | with )(.+)")
        val TRANSLATE = listOf(Regex("(?i)translate (.+) (?:to|into) (\\p{L}+)"), Regex("(?i)how (?:do|would|can) (?:i|you) say (.+) in (\\p{L}+)"))
        val CALENDAR = listOf(
            Regex("(?i)(?:what's|what is|show me|read)(?: on)?(?: in)? my (?:calendar|agenda|schedule|diary)(?: like)?((?: on| for)? .+)?"),
            Regex("(?i)what(?:'s| is) on (.+)"),
            Regex("(?i)(?:what do i have|do i have anything|have i got anything|am i free)(?: on| planned)?( .+)?"),
        )
        val THEMES = mapOf("light" to Theme.LIGHT, "dark" to Theme.DARK, "black" to Theme.BLACK, "high contrast" to Theme.HIGH_CONTRAST, "wallpaper" to Theme.WALLPAPER, "wallpaper colours" to Theme.WALLPAPER, "wallpaper colors" to Theme.WALLPAPER)
        val PAGES = mapOf(
            "wifi" to SettingsPage.WIFI, "wi fi" to SettingsPage.WIFI, "bluetooth" to SettingsPage.BLUETOOTH, "mobile data" to SettingsPage.MOBILE_DATA,
            "location" to SettingsPage.LOCATION, "flight mode" to SettingsPage.FLIGHT_MODE, "airplane mode" to SettingsPage.FLIGHT_MODE,
            "display" to SettingsPage.DISPLAY, "sound" to SettingsPage.SOUND, "battery" to SettingsPage.BATTERY, "app" to SettingsPage.APPS, "phone" to SettingsPage.ALL, "android" to SettingsPage.ALL,
        )
    }
}

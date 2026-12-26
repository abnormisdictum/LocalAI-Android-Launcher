package launcher.app

import android.text.format.DateUtils
import java.time.LocalDate
import launcher.communication.agenda
import launcher.communication.doing
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.Alert
import launcher.contracts.Arrived
import launcher.contracts.Days
import launcher.contracts.OwnCalendar
import launcher.contracts.Person
import launcher.contracts.Problem
import launcher.contracts.Use
import launcher.contracts.Verdict
import launcher.contracts.Whose

/** What came of an action, in words. [words] is whose words are in it. */
class Outcome(val text: String, val words: Whose = Whose.OWN)

/** Takes an action from a wish to its end: fills in what is missing, has it checked, asks for the yes, and hands it to the module that does it. */
class Doer(private val modules: Modules, private val phone: Phone, private val consent: Consent, private val upkeep: Upkeep) {
    /** [aloud] when the person is talking rather than typing; [words] is whose words are behind the wish. [onWords] hears what comes of it as far as it is written, when it is written slowly. */
    suspend fun perform(wish: Action, aloud: Boolean, words: Whose, onWords: (String) -> Unit = {}): Outcome {
        val action = complete(wish, aloud)
        when (val verdict = modules.security.use { it.check(action, phone.isLocked, words) }) {
            is Verdict.No -> throw Problem(verdict.why)
            Verdict.Ask -> if (!consent.agrees(action, aloud && !modules.settings.use { it.read() }.tapOnly)) return Outcome("OK, I won't.")
            Verdict.Go -> Unit
        }
        return Outcome(act(action, onWords), modules.security.use { it.wordsOf(action) })
    }

    /** [action] with the person's number, and with its text in the language it should be sent in. */
    private suspend fun complete(action: Action, aloud: Boolean): Action = when (action) {
        is Action.Call -> action.copy(to = person(action.to, aloud))
        is Action.SendText -> person(action.to, aloud).let { to -> if (action.language.isEmpty()) action.copy(to = to) else action.copy(to = to, text = translate(action.text, action.language), original = action.text) }
        is Action.WriteWhatsApp -> person(action.to, aloud).let { to -> if (action.language.isEmpty()) action.copy(to = to) else action.copy(to = to, text = translate(action.text, action.language), original = action.text) }
        is Action.Reply -> messageFrom(action.to.from).let { to -> if (action.language.isEmpty()) action.copy(to = to) else action.copy(to = to, text = translate(action.text, action.language), original = action.text) }
        is Action.AddAppointment -> { need(Access.CALENDAR, "use your calendar"); action.copy(calendar = calendarToFill(aloud)) }
        else -> action
    }

    private suspend fun person(wanted: Person, aloud: Boolean): Person {
        if (wanted.name.any(Char::isLetter)) need(Access.CONTACTS, "find ${wanted.name}")
        val found = modules.contacts.use { it.find(wanted.name) }
        if (found.isEmpty()) throw Problem("There is nobody called ${wanted.name} in your contacts.")
        if (found.size == 1) return found.single()
        val few = found.take(MOST_CHOICES)
        val picked = consent.choose("Which ${wanted.name}?", few.map { "${it.name}, ${it.kind} ending ${it.number.takeLast(4)}" }, aloud) ?: throw Problem("OK, I won't.")
        return few[picked]
    }

    private suspend fun translate(text: String, language: String): String {
        upkeep.needModel(Use.CHAT)
        val request = modules.translator.use { it.request(text, language) }
        val reply = modules.router.use { router -> router.ask(Use.CHAT) { it.answer(request, emptyList()) } }
        return modules.translator.use { it.read(text, reply) }
    }

    /** Does [action] and tells what came of it. */
    private suspend fun act(action: Action, onWords: (String) -> Unit): String {
        when (action) {
            is Action.OpenApp -> modules.links.use { it.open(action.app) }
            is Action.OpenShortcut -> modules.links.use { it.open(action.shortcut) }
            is Action.Call -> { need(Access.PHONE, "make calls"); modules.calls.use { it.call(action.to) } }
            is Action.SendText -> { need(Access.SEND_TEXTS, "send texts"); modules.texts.use { it.send(action.to, action.text) } }
            is Action.WriteWhatsApp, is Action.Timer, is Action.Alarm, is Action.Navigate, is Action.Play, is Action.SearchWeb -> openLink(action)
            is Action.Volume -> modules.phoneSettings.use { it.volume(action.percent) }
            is Action.Brightness -> { need(Access.BRIGHTNESS, "change the brightness"); modules.phoneSettings.use { it.brightness(action.percent) } }
            is Action.Torch -> modules.phoneSettings.use { it.torch(action.on) }
            is Action.OpenSettings -> modules.phoneSettings.use { it.open(action.page) }
            is Action.UseTheme -> upkeep.choose { it.copy(theme = action.theme) }
            is Action.Remember -> upkeep.remember(action.note)
            is Action.Translate -> return translate(action.text, action.language)
            is Action.ReadTexts -> return texts(action.from)
            is Action.ReadNotifications -> return notifications(action.from)
            is Action.ClearNotifications -> { val some = alerts(action.from); modules.notifications.use { it.clear(some) } }
            is Action.Reply -> modules.notifications.use { it.reply(action.to, action.text) }
            is Action.ReadCalendar -> return calendar(action.days)
            is Action.AddAppointment -> modules.calendar.use { it.add(action.what, requireNotNull(action.calendar)) }
            is Action.MissedCalls -> return missedCalls()
            is Action.SearchKnowledge -> return knowledge(action.words)
            is Action.AskAgent -> return askAgent(action, onWords)
            is Action.FindAppActions -> return modules.catalogue.use { it.find(action.words) }
        }
        return doing(action)
    }

    private suspend fun askAgent(action: Action.AskAgent, onWords: (String) -> Unit): String {
        modules.communication.use { talk -> talk.show { it.copy(doing = doing(action)) } }
        return modules.agents.use { it.ask(action.chat, action.text, onWords) }
    }

    private fun openLink(action: Action) {
        val link = modules.catalogue.use { it.link(action) } ?: throw Problem("The launcher doesn't know how to do that.")
        modules.links.use { it.open(link) }
    }

    /** The latest texts, with login codes hidden before anything else sees them. */
    private suspend fun texts(from: String): String {
        need(Access.READ_TEXTS, "read texts")
        val named = modules.texts.use { it.latest(lately()) }.map { text -> text.copy(from = nameOf(text.from), text = modules.security.use { it.hideCodes(text.text) }) }
        val wanted = named.filter { from.isBlank() || it.from.contains(from.trim(), ignoreCase = true) }.take(MOST_TEXTS)
        return if (wanted.isEmpty()) "No texts in the last two days." else wanted.joinToString("\n", transform = ::oneLine)
    }

    /** What waits, with login codes hidden before anything else sees them. */
    private suspend fun notifications(from: String): String {
        val lines = alerts(from).take(MOST_TEXTS).map { alert -> oneLine(Arrived(listOf(alert.app, alert.from).filter(String::isNotEmpty).joinToString(", "), alert.text, alert.at)) }
        return if (lines.isEmpty()) "No notifications are waiting." else lines.joinToString("\n") { line -> modules.security.use { it.hideCodes(line) } }
    }

    /** The newest message from [person] that can be replied to. */
    private suspend fun messageFrom(person: String): Alert = alerts(person).find { it.canReply } ?: throw Problem("No message from $person is waiting that can be replied to.")

    /** What waits from the person or app called [from], or from all when it is empty. */
    private suspend fun alerts(from: String): List<Alert> {
        need(Access.NOTIFICATIONS, "read notifications")
        return modules.notifications.use { it.waiting() }.filter { it.from.contains(from.trim(), ignoreCase = true) || it.app.contains(from.trim(), ignoreCase = true) }
    }

    private suspend fun calendar(days: Days): String {
        need(Access.CALENDAR, "use your calendar")
        val read = calendars()
        if (read.isEmpty()) throw Problem("The launcher finds no calendar on this phone to read. See Settings, Calendars.")
        val on = modules.calendar.use { it.on(days, without = calendarsOff()) }
        return agenda(on, days, LocalDate.now()) + if (on.isEmpty()) " I looked in: ${read.joinToString { it.name }}." else ""
    }

    /** The calendar that new appointments go to: the person's choice, which is asked for once and kept. */
    private suspend fun calendarToFill(aloud: Boolean): OwnCalendar {
        val fit = calendars().filter { it.writable }
        val chosen = modules.settings.use { it.read() }.calendarToFill
        fit.find { it.id == chosen }?.let { return it }
        if (fit.isEmpty()) throw Problem("There is no calendar on this phone that the launcher can add to. See Settings, Calendars.")
        if (fit.size == 1) return fit.single()
        val few = fit.take(MOST_CHOICES)
        val picked = consent.choose("Which calendar do new events go to?", few.map { "${it.name}, ${it.source}" }, aloud) ?: throw Problem("OK, I won't.")
        upkeep.choose { it.copy(calendarToFill = few[picked].id) }
        return few[picked]
    }

    private fun calendars() = calendarsOff().let { off -> modules.calendar.use { it.all() }.filter { it.id !in off } }

    private fun calendarsOff() = modules.settings.use { it.read() }.calendarsOff

    private suspend fun missedCalls(): String {
        need(Access.MISSED_CALLS, "see missed calls")
        val missed = modules.calls.use { it.missed(lately()) }
        return if (missed.isEmpty()) "No missed calls in the last two days." else missed.joinToString("\n", transform = ::oneLine)
    }

    private fun oneLine(arrived: Arrived) = "${arrived.from}, ${DateUtils.getRelativeTimeSpanString(arrived.at)}: ${arrived.text}"

    private suspend fun knowledge(words: String): String {
        val passages = modules.library.use { it.search(words) }
        return if (passages.isEmpty()) "Nothing in Knowledge fits." else passages.joinToString("\n\n") { "From ${it.source}: ${it.text}" }
    }

    /** Without access to the contacts, a number is still a name. */
    private fun nameOf(number: String) = if (Access.CONTACTS in phone.granted) modules.contacts.use { it.nameOf(number) } else number

    private suspend fun need(access: Access, what: String) {
        if (!phone.allow(access)) throw Problem("The launcher may not $what yet. Allow it in Settings, Phone access.")
    }

    private fun lately() = System.currentTimeMillis() - 2 * DateUtils.DAY_IN_MILLIS

    private companion object {
        const val MOST_CHOICES = 5
        const val MOST_TEXTS = 15
    }
}

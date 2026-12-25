package launcher.app

import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlinx.coroutines.supervisorScope
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.Choices
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Use
import launcher.contracts.View
import launcher.contracts.Wake

/**
 * The main app: it starts the modules, passes what the person does to the one that handles it, and
 * shows what goes wrong. It does nothing itself. Everything here runs one after the other, off the
 * screen's thread.
 */
class Orchestrator(private val modules: Modules, private val view: MutableStateFlow<View>, private val phone: Phone) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1) + CoroutineExceptionHandler { _, fault -> unexpected(fault) })
    private val upkeep = Upkeep(modules)
    private val keeper = ModelKeeper(modules, phone)
    private val voice = Voice(modules, phone, scope, { upkeep.needModel(Use.HEAR) })
    private val widgets = WidgetKeeper(modules, phone, upkeep)
    private val consent = Consent(modules, voice)
    private val turn = Turn(modules, Doer(modules, phone, consent, upkeep), upkeep)

    /** The request being answered. There is one at a time: a new one ends it. */
    private var request: Job? = null

    /** Keeping the launcher running while it downloads. */
    private var carrying: Job? = null

    /** Waiting for the wake word, whenever that may be. */
    private var waiting: Job? = null

    /** Starts every module that has work to do from the beginning. Each on its own: one that fails doesn't stop the others. */
    fun start() {
        run { upkeep.loadChoices(); if (!view.value.choices.setUp) go(Page.SETUP) }
        run { upkeep.scanApps() }
        run { modules.scanner.use { scanner -> scanner.watch { run { upkeep.scanApps() } } } }
        run { if (view.value.choices.server != null) upkeep.checkServer() }
        run { modules.presence.use { presence -> presence.watch { inUse -> view.update { it.copy(awake = inUse) } } } }
        run { keeper.unfinished().forEach { offer -> run { keeper.fetch(offer) } } }
        carrying?.cancel()
        carrying = run { view.map { Carried(current(it), it.onScreen) }.distinctUntilChanged().collect { carry(it.download) } }
        waiting?.cancel()
        waiting = run { view.map(::awaited).distinctUntilChanged().collectLatest { words -> while (words != null) waitFor(words) } }
    }

    /** The launcher came to the front. */
    fun shown() {
        run { view.update { it.copy(granted = phone.granted, offered = phone.offered, isHome = phone.isHome, onScreen = true) } }
        run { stay() }
        run { if (request?.isActive != true) turn.show() }
        run { upkeep.scanDaily() }
        run { upkeep.refresh() }
    }

    /** Another app, or nothing, is on the screen now. */
    fun hidden() = view.update { it.copy(onScreen = false) }

    /** The person selected [text] in another app and chose Translate. */
    fun translate(text: String) = ask { turn.answer(text, Action.Translate(text, "English")) }

    fun on(event: Event) {
        when (event) {
            is Event.Ask -> run { typed(event.words) }
            Event.Speak -> run { speak() }
            Event.DoneSpeaking -> voice.finish()
            Event.Stop -> run { stop() }
            is Event.Answer -> run { modules.communication.use { it.answer(event.yes) } }
            is Event.Pick -> run { modules.communication.use { it.pick(event.index) } }
            is Event.Go -> run { go(event.page) }
            Event.NewChat -> run { request?.cancelAndJoin(); turn.startAnew() }
            Event.ReadNotice -> notice("")
            is Event.Open -> run { open(event.app) }
            is Event.LongPress -> run { upkeep.menu(event.app) }
            Event.CloseMenu -> closeMenu()
            is Event.OpenShortcut -> run { closeMenu(); modules.links.use { it.open(event.shortcut) } }
            is Event.Pin -> run { closeMenu(); pin(event.app, event.on) }
            is Event.AboutApp -> run { closeMenu(); modules.links.use { it.about(event.app) } }
            is Event.AddWidget -> run { if (widgets.add(event.offer)) go(Page.HOME) }
            is Event.RemoveWidget -> run { widgets.remove(event.widget) }
            is Event.Connect -> run { if (Build.VERSION.SDK_INT >= 37) phone.allow(Access.HOME_NETWORK); upkeep.connect(event.server) }
            is Event.Choose -> run { choose(event.choices) }
            Event.TryVoice -> run { notice(""); voice.say("Hello. This is how I sound.") }
            is Event.Allow -> run { allow(event.access) }
            is Event.OpenSettings -> run { modules.phoneSettings.use { it.open(event.page) } }
            Event.BecomeHome -> run { phone.becomeHome(); view.update { it.copy(isHome = phone.isHome) } }
            is Event.Fetch -> run { notice(""); keeper.fetch(event.offer) }
            is Event.StopFetch -> run { keeper.stop(event.offer) }
            Event.PickModel -> run { notice(""); keeper.pick() }
            is Event.Drop -> run { keeper.drop(event.use) }
            is Event.TryAgain -> run { modules.tryAgain(event.module); start() }
        }
    }

    private fun go(page: Page) {
        // The first setup has its own list of the same pages.
        val to = if (page == Page.SETTINGS && !view.value.choices.setUp) Page.SETUP else page
        val visits = if (to == Page.CONNECTIONS) modules.connection.use { it.visits() } else emptyList()
        if (to == Page.TALKING && view.value.choices.server != null) run { upkeep.checkServer() }
        if (to == Page.CALENDARS) run { showCalendars() }
        if (to == Page.OFFLINE) run { keeper.look() }
        if (to == Page.ADD_WIDGET) run { val offers = modules.widgets.use { it.offers() }; view.update { it.copy(widgetOffers = offers) } }
        view.update { it.copy(page = to, visits = visits, granted = phone.granted, isHome = phone.isHome) }
    }

    private suspend fun showCalendars() {
        if (!phone.allow(Access.CALENDAR)) throw Problem("The launcher may not use your calendar yet. Allow it in Settings, Phone access.")
        val calendars = modules.calendar.use { it.all() }
        view.update { it.copy(calendars = calendars, granted = phone.granted) }
    }

    /** Typed words answer the question on the screen when they fit it; otherwise they are a new request. */
    private fun typed(words: String) {
        if (!modules.communication.use { it.hear(words) }) ask { turn.answer(words, aloud = false) }
    }

    /** The microphone button: an answer while a question waits, a new request otherwise. */
    private suspend fun speak() {
        when {
            view.value.card == null -> { warmUp(); ask { upkeep.needModel(Use.HEAR); talk(voice.listen()) } }
            view.value.choices.tapOnly -> notice("You chose to say yes by tap only.")
            !view.value.listening && !consent.listen() -> notice("Please say yes or no, or tap.")
        }
    }

    /** Answers what was [said] and, if the person likes that, listens again until nothing more is said. */
    private suspend fun talk(said: String?) {
        var words = said
        while (words != null) {
            aloud(words)
            words = if (view.value.choices.keepListening) voice.listen() else null
        }
    }

    /** The wake word to wait for as things are [now]; null for none. While a request is being answered, that needs the microphone. */
    private fun awaited(now: View): String? {
        val wanted = when (now.choices.wake) {
            Wake.NEVER -> false
            Wake.ON_SCREEN -> now.onScreen
            Wake.ALWAYS -> now.awake
        }
        return now.choices.wakeWords.takeIf { wanted && now.doing.isEmpty() && Access.MICROPHONE in now.granted }
    }

    /** Waits for the wake word [words] and answers what is said after it. After a fault it rests a moment. */
    private suspend fun waitFor(words: String) {
        try {
            val coming = voice.listenAfter(words, ::comeForward) ?: return
            ask { talk(voice.text(coming)) }.join()
        } catch (problem: Problem) {
            notice(problem.message)
            delay(REST_MS)
        }
    }

    /** Has the server get ready to listen and speak, while the person is still talking. */
    private fun warmUp() = listOfNotNull(Use.HEAR, Use.SPEAK.takeIf { view.value.choices.speakReplies }).forEach { use -> run { upkeep.warmUp(use) } }

    private fun comeForward() {
        warmUp()
        go(Page.HOME)
        if (!view.value.onScreen) phone.show()
    }

    /** Stays in the background only for the wake word. */
    private fun stay() = modules.presence.use { if (view.value.choices.wake == Wake.ALWAYS && Access.MICROPHONE in phone.granted) it.stay() else it.leave() }

    /** What is being downloaded: its name and percentage. It is looked at again whenever the launcher comes to the screen, as Android may have refused before. */
    private data class Carried(val download: Pair<String, Int>?, val onScreen: Boolean)

    private fun current(now: View): Pair<String, Int>? = now.offline.downloads.filter { it.problem.isEmpty() }.let { left -> left.find { it.started } ?: left.firstOrNull() }
        ?.let { it.offer.name to if (it.whole > 0) (100 * it.bytes / it.whole).toInt() else 0 }

    /** Keeps the launcher running as long as there is a [download]. */
    private fun carry(download: Pair<String, Int>?) = modules.presence.use { if (download == null) it.downloaded() else it.download(download.first, download.second) }

    private suspend fun choose(choices: Choices) {
        val before = view.value.choices.wake
        upkeep.choose { now -> choices.copy(server = now.server, projectId = now.projectId) }
        if (choices.wake == before) return
        if (choices.wake != Wake.NEVER) phone.allow(Access.MICROPHONE)
        if (choices.wake == Wake.ALWAYS) phone.allow(Access.NOTIFY)
        view.update { it.copy(granted = phone.granted) }
        stay()
    }

    /** Answers [words], and reads the answer aloud while it is written if there is a voice. */
    private suspend fun aloud(words: String) = supervisorScope {
        val reader = if (hasVoice()) Reader(this, voice::say) else null
        val answer = turn.answer(words, aloud = true, reader)
        reader?.finish(answer)
        reader?.problem?.let { throw it }
    }

    private fun hasVoice() = view.value.choices.speakReplies && (view.value.choices.speakModel.isNotEmpty() || modules.phoneCan(Use.SPEAK))

    /** Ends the request. The screen is free at once, also when an engine needs a moment to stop. */
    private fun stop() {
        request?.cancel()
        view.update { it.copy(doing = "", writing = "") }
    }

    /** Runs [work] as the one request, in place of any other. */
    private fun ask(work: suspend () -> Unit) = run {
        request?.cancelAndJoin()
        request = run {
            view.update { it.copy(page = Page.HOME, notice = "", doing = "One moment") }
            try { work() } finally { view.update { it.copy(doing = "", writing = "") } }
        }
    }

    /** Opens [app] straight away: tapping an icon needs no AI, voice, server or security check. */
    private fun open(app: App) {
        modules.links.use { it.open(app) }
        go(Page.HOME)
    }

    private fun pin(app: App, on: Boolean) = upkeep.choose { it.copy(pinned = if (on) (it.pinned + app.id).distinct().takeLast(MOST_PINNED) else it.pinned - app.id) }

    private suspend fun allow(access: Access) {
        if (access in phone.granted) modules.phoneSettings.use { it.open(SettingsPage.THIS_APP) } else phone.allow(access)
        view.update { it.copy(granted = phone.granted) }
    }

    private fun closeMenu() = view.update { it.copy(menu = null) }

    private fun notice(text: String) = view.update { it.copy(notice = text) }

    private fun run(work: suspend () -> Unit): Job = scope.launch {
        try { work() } catch (problem: Problem) { notice(problem.message) }
    }

    /** A fault of the orchestrator itself: the home screen must stay, whatever happens. */
    private fun unexpected(fault: Throwable) {
        Log.e("Launcher", "The orchestrator had a fault", fault)
        notice("Something went wrong. Please try again.")
    }

    private companion object {
        const val MOST_PINNED = 4
        const val REST_MS = 5_000L
    }
}

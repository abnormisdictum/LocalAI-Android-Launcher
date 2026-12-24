package launcher.app

import android.os.Build
import android.util.Log
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import launcher.contracts.Access
import launcher.contracts.Action
import launcher.contracts.App
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.Problem
import launcher.contracts.SettingsPage
import launcher.contracts.Use
import launcher.contracts.View

/**
 * The main app: it starts the modules, passes what the person does to the one that handles it, and
 * shows what goes wrong. It does nothing itself. Everything here runs one after the other, off the
 * screen's thread.
 */
class Orchestrator(private val modules: Modules, private val view: MutableStateFlow<View>, private val phone: Phone) {
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Default.limitedParallelism(1) + CoroutineExceptionHandler { _, fault -> unexpected(fault) })
    private val upkeep = Upkeep(modules)
    private val keeper = ModelKeeper(modules, phone)
    private val voice = Voice(modules, phone)
    private val widgets = WidgetKeeper(modules, phone, upkeep)
    private val consent = Consent(modules, voice)
    private val turn = Turn(modules, Doer(modules, phone, consent, upkeep), upkeep)

    /** The request being answered. There is one at a time: a new one ends it. */
    private var request: Job? = null

    /** The model being downloaded or taken in. There is one at a time too. */
    private var fetching: Job? = null

    /** Starts every module that has work to do from the beginning. Each on its own: one that fails doesn't stop the others. */
    fun start() {
        run { upkeep.loadChoices(); if (!view.value.choices.setUp) go(Page.SETUP) }
        run { upkeep.scanApps() }
        run { modules.scanner.use { scanner -> scanner.watch { run { upkeep.scanApps() } } } }
        run { if (view.value.choices.server != null) upkeep.checkServer() }
    }

    /** The launcher came to the front. */
    fun shown() {
        run { view.update { it.copy(granted = phone.granted, offered = phone.offered, isHome = phone.isHome) } }
        run { if (request?.isActive != true) turn.show() }
        run { upkeep.scanDaily() }
        run { upkeep.refresh() }
    }

    /** The person selected [text] in another app and chose Translate. */
    fun translate(text: String) = ask { turn.answer(text, Action.Translate(text, "English")) }

    fun on(event: Event) {
        when (event) {
            is Event.Ask -> run { typed(event.words) }
            Event.Speak -> run { speak() }
            Event.DoneSpeaking -> voice.finish()
            Event.Stop -> run { request?.cancelAndJoin() }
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
            is Event.Choose -> run { upkeep.choose { now -> event.choices.copy(server = now.server, projectId = now.projectId) } }
            is Event.Allow -> run { allow(event.access) }
            is Event.OpenSettings -> run { modules.phoneSettings.use { it.open(event.page) } }
            Event.BecomeHome -> run { phone.becomeHome(); view.update { it.copy(isHome = phone.isHome) } }
            is Event.Fetch -> fetch { keeper.fetch(event.offer) }
            Event.StopFetch -> run { fetching?.cancelAndJoin() }
            Event.PickModel -> fetch { keeper.pick() }
            is Event.Drop -> run { keeper.drop(event.use) }
            is Event.TryAgain -> run { modules.tryAgain(event.module); start() }
        }
    }

    private fun go(page: Page) {
        // The first setup has its own list of the same pages.
        val to = if (page == Page.SETTINGS && !view.value.choices.setUp) Page.SETUP else page
        val visits = if (to == Page.CONNECTIONS) modules.connection.use { it.visits() } else emptyList()
        if (to == Page.OFFLINE) run { keeper.look() }
        if (to == Page.ADD_WIDGET) run { val offers = modules.widgets.use { it.offers() }; view.update { it.copy(widgetOffers = offers) } }
        view.update { it.copy(page = to, visits = visits, granted = phone.granted, isHome = phone.isHome) }
    }

    /** Typed words answer the question on the screen when they fit it; otherwise they are a new request. */
    private fun typed(words: String) {
        if (!modules.communication.use { it.hear(words) }) ask { turn.answer(words, aloud = false) }
    }

    /** The microphone button: an answer while a question waits, a new request otherwise. */
    private suspend fun speak() {
        when {
            view.value.card == null -> ask { upkeep.needModels(); voice.listen()?.let { aloud(it) } }
            view.value.choices.tapOnly -> notice("You chose to say yes by tap only.")
            !view.value.listening && !consent.listen() -> notice("Please say yes or no, or tap.")
        }
    }

    private suspend fun aloud(words: String) {
        val answer = turn.answer(words, aloud = true)
        if (view.value.choices.speakReplies && (view.value.choices.speakModel.isNotEmpty() || modules.phoneCan(Use.SPEAK))) voice.say(answer)
    }

    /** Runs [work] as the one request, in place of any other. */
    private fun ask(work: suspend () -> Unit) = run {
        request?.cancelAndJoin()
        request = run {
            view.update { it.copy(page = Page.HOME, notice = "", doing = "One moment") }
            try { work() } finally { view.update { it.copy(doing = "", writing = "") } }
        }
    }

    private fun fetch(work: suspend () -> Unit) {
        notice("")
        if (fetching?.isActive == true) notice("Another model is still on its way.") else fetching = run(work)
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
    }
}

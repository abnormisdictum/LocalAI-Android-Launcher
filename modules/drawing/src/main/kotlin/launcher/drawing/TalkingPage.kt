package launcher.drawing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import launcher.contracts.Access
import launcher.contracts.Agent
import launcher.contracts.Choices
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.Pause
import launcher.contracts.PhoneUse
import launcher.contracts.ServerVoice
import launcher.contracts.Use
import launcher.contracts.View
import launcher.contracts.firstFor

/** Who thinks, listens and speaks, each on its own and with its models; and how a conversation goes. */
@Composable
internal fun TalkingPage(view: View, on: (Event) -> Unit) = PageOf("Models and voice", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    fun choose(new: Choices) = on(Event.Choose(new))
    listOf(view.check.problem, view.notice).filter(String::isNotEmpty).forEach { Text(it, style = Type.body, color = LocalPalette.current.accent) }
    Downloads(view.offline.downloads, on)

    Title("Thinking")
    Assistant(view) { choose(choices.copy(agent = it)) }
    if (choices.agent == null) Who(view, Use.CHAT, choices.chatModel, { choose(choices.copy(chatModel = it)) }, on)
    else StepsIn(view, on)

    Title("Listening")
    Who(view, Use.HEAR, choices.hearModel, { choose(choices.copy(hearModel = it)) }, on)
    DropDown("When you stop talking", PAUSES.getValue(choices.pause), PAUSES.values.toList()) { choose(choices.copy(pause = PAUSES.keys.elementAt(it))) }

    Title("Voice")
    Who(view, Use.SPEAK, choices.speakModel, { choose(choices.copy(speakModel = it, voice = view.check.voices.firstFor(it))) }, on)
    if (choices.phoneUse[Use.SPEAK] != PhoneUse.ALWAYS) VoiceChoice(view, on)
    WideButton("Hear this voice", Modifier.fillMaxWidth()) { on(Event.TryVoice) }

    Title("Conversation")
    SwitchRow("Read answers aloud", "When you asked by voice", choices.speakReplies) { choose(choices.copy(speakReplies = it)) }
    SwitchRow("Keep the conversation going", "Listens again after each spoken answer, until you say nothing", choices.keepListening) { choose(choices.copy(keepListening = it)) }
    SwitchRow("Bubble over other apps", "Stays with you when you open an app by voice", Access.BUBBLE in view.granted) { on(Event.Allow(Access.BUBBLE)) }
    SwitchRow("Say yes by tap only", "Then nobody else in the room can agree for you", choices.tapOnly) { choose(choices.copy(tapOnly = it)) }

    Title("Models on this phone")
    Words("${size(view.offline.free)} free. Nothing is downloaded until you ask for it here.")
    SwitchRow("Download over mobile data", "Otherwise only on Wi-Fi", choices.anyNetwork) { choose(choices.copy(anyNetwork = it)) }
    OtherModels(view, on)
}

/** Who does [use], and with which model: only the lists that matter for that choice are there. */
@Composable
private fun Who(view: View, use: Use, model: String, onModel: (String) -> Unit, on: (Event) -> Unit) {
    val who = view.choices.phoneUse.getValue(use)
    DropDown("Done by", WHO.getValue(who), WHO.values.toList()) { on(Event.Choose(view.choices.copy(phoneUse = view.choices.phoneUse + (use to WHO.keys.elementAt(it))))) }
    if (who != PhoneUse.ALWAYS) ServerModel(view, use, model, onModel)
    if (who != PhoneUse.NEVER) PhoneModel(view, use, on)
}

@Composable
private fun ServerModel(view: View, use: Use, chosen: String, onChoose: (String) -> Unit) {
    val fitting = view.check.models.filter { use in it.uses }.map { it.id }
    if (fitting.isEmpty()) SettingRow("Model on your server", chosen.ifEmpty { "Your server has no model for this yet." }, {})
    else DropDown("Model on your server", chosen.ifEmpty { "Not chosen yet" }, fitting) { onChoose(fitting[it]) }
}

/** The one model that the phone keeps for [use]. Choosing another downloads it. */
@Composable
private fun PhoneModel(view: View, use: Use, on: (Event) -> Unit) {
    val offline = view.offline
    val kept = offline.kept.find { it.use == use }
    val offers = offline.offers.filter { it.use == use && it.name != kept?.name && offline.downloads.none { going -> going.offer.id == it.id } }
    val options = offers.map { "Download ${it.name}, ${size(it.bytes)}" to Event.Fetch(it) } + listOfNotNull(kept?.let { "Remove ${it.name}" to Event.Drop(use) })
    DropDown("Model on this phone", kept?.let { "${it.name}, ${size(it.bytes)}" } ?: "None yet, so your server does it. Tap to download one.", options.map { it.first }) { on(options[it].second) }
}

/** Whom the person talks to: a model, or an agent that they made on the server. */
@Composable
private fun Assistant(view: View, onChoose: (Agent?) -> Unit) {
    val agents = view.check.agents
    val chosen = view.choices.agent
    if (agents.isEmpty() && chosen == null) return SettingRow("Your assistant", "$MODEL. Make an agent in LocalAI to talk to that instead.", {})
    DropDown("Your assistant", chosen?.name ?: MODEL, listOf(MODEL) + agents.map { "${it.name}, your agent" }) { onChoose(agents.getOrNull(it - 1)) }
    if (chosen != null) Words("You talk to ${chosen.name} directly, with the tools and Knowledge you gave it in LocalAI. It can use this phone too, and the launcher still asks before calls and messages.")
}

/** An agent lives on the server, so a model on the phone can answer while that is away. */
@Composable
private fun StepsIn(view: View, on: (Event) -> Unit) {
    val allowed = view.choices.phoneUse[Use.CHAT] != PhoneUse.NEVER
    SwitchRow("This phone answers when your server is away", "With a model on this phone, without your agent's tools", allowed) { yes ->
        on(Event.Choose(view.choices.copy(phoneUse = view.choices.phoneUse + (Use.CHAT to if (yes) PhoneUse.WHEN_AWAY else PhoneUse.NEVER))))
    }
    if (allowed) PhoneModel(view, Use.CHAT, on)
}

/** One of the voices that the server names for the model, or the server's own choice. */
@Composable
private fun VoiceChoice(view: View, on: (Event) -> Unit) {
    val voices = view.check.voices.filter { it.model in setOf("", view.choices.speakModel) }
    val chosen = voices.find { it.id == view.choices.voice }
    val first = if (voices.any { it.needed }) emptyList() else listOf(ServerVoice("", OWN))
    fun choose(voice: String) = on(Event.Choose(view.choices.copy(voice = voice)))
    if (voices.isNotEmpty()) DropDown("Which voice", chosen?.name ?: view.choices.voice.ifEmpty { OWN }, (first + voices).map { it.name }) { index -> choose((first + voices)[index].id) }
    if (chosen == null) VoiceName(view.choices, on)
}

/** Many voice models have several voices, by name. */
@Composable
private fun VoiceName(choices: Choices, on: (Event) -> Unit) {
    var name by remember(choices.voice) { mutableStateOf(choices.voice) }
    OutlinedTextField(name, { name = it; on(Event.Choose(choices.copy(voice = it.trim()))) }, Modifier.fillMaxWidth(), label = { Text("Voice name, or empty for the server's choice") }, singleLine = true)
}

private const val MODEL = "An AI model"
private const val OWN = "The server's choice"
private val WHO = mapOf(PhoneUse.NEVER to "Your server", PhoneUse.WHEN_AWAY to "Your server, or this phone when it is away", PhoneUse.ALWAYS to "This phone")
private val PAUSES = mapOf(Pause.SHORT to "Answer quickly", Pause.NORMAL to "Answer after about a second", Pause.LONG to "Give me time, about two seconds")

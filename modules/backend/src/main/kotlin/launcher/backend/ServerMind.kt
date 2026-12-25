package launcher.backend

import java.util.concurrent.ConcurrentHashMap
import launcher.contracts.Heard
import launcher.contracts.Message
import launcher.contracts.Mind
import launcher.contracts.Problem
import launcher.contracts.Sound
import launcher.contracts.Tool
import launcher.contracts.WebRequest
import launcher.contracts.Wire
import org.json.JSONObject

/** Which of the server's models to use, now. An empty one has not been chosen. */
data class Models(val chat: String, val hear: String, val speak: String, val voice: String = "")

/** LocalAI thinking, listening and speaking, with the models that [models] names. */
class ServerMind(private val wire: Wire, private val models: () -> Models) : Mind {
    /** The voice models that can't send their sound while they make it. */
    private val slowVoices = ConcurrentHashMap.newKeySet<String>()

    override suspend fun answer(messages: List<Message>, tools: List<Tool>, onWords: (String) -> Unit): Message {
        val request = chatRequest(chosen(models().chat, "chat"), messages, tools)
        return wire.ask(WebRequest("POST", "/v1/chat/completions", request.toString().toByteArray(), patienceMs = THINKING_MS)) { readReply(it, onWords) }
    }

    override suspend fun hear(speech: Sound): Heard {
        val form = Form().field("model", chosen(models().hear, "speech to text")).field("response_format", "verbose_json").file("file", "speech.wav", "audio/wav", encodeWav(speech))
        return wire.ask(WebRequest("POST", "/v1/audio/transcriptions", form.bytes(), form.type)) { answer ->
            JSONObject(answer.bufferedReader().readText()).let { Heard(it.text("text").trim(), it.text("language")) }
        }
    }

    /** Not every voice model can send its sound while it makes it: one that can't is asked again for all of it, and so from then on. */
    override suspend fun speak(text: String, onSound: (Sound) -> Unit) {
        val model = chosen(models().speak, "voice")
        var begun = false
        try {
            speak(model, text, stream = model !in slowVoices) { begun = true; onSound(it) }
        } catch (problem: Problem) {
            if (begun || problem.unreachable || model in slowVoices) throw problem
            try { speak(model, text, stream = false, onSound) } catch (still: Problem) { throw silent(still) }
            slowVoices += model
        }
    }

    /** LocalAI doesn't say why a voice failed, so this says what to look at. */
    private fun silent(problem: Problem) = if (problem.unreachable) problem else Problem("Your server's voice model made no sound. Some need the name of a voice: see Settings, Models and voice. (${problem.message})", cause = problem)

    private suspend fun speak(model: String, text: String, stream: Boolean, onSound: (Sound) -> Unit) {
        val request = JSONObject().put("model", model).put("input", text).put("response_format", "wav").put("stream", stream)
        models().voice.takeIf(String::isNotBlank)?.let { request.put("voice", it) }
        wire.ask(WebRequest("POST", "/v1/audio/speech", request.toString().toByteArray())) { readWav(it, onSound) }
    }

    private fun chosen(model: String, what: String) = model.ifBlank { throw Problem("Your server has no $what model yet. Install one there, then choose it in Settings.", unreachable = true) }

    private companion object {
        /** A large model may take minutes to load before its first word. */
        const val THINKING_MS = 300_000
    }
}

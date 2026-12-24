package launcher.backend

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

    override suspend fun speak(text: String): Sound {
        val request = JSONObject().put("model", chosen(models().speak, "voice")).put("input", text).put("response_format", "wav")
        models().voice.takeIf(String::isNotBlank)?.let { request.put("voice", it) }
        return wire.ask(WebRequest("POST", "/v1/audio/speech", request.toString().toByteArray())) { decodeWav(it.readBytes()) }
    }

    private fun chosen(model: String, what: String) = model.ifBlank { throw Problem("Your server has no $what model yet. Install one there, then choose it in Settings.", unreachable = true) }

    private companion object {
        /** A large model may take minutes to load before its first word. */
        const val THINKING_MS = 300_000
    }
}

package launcher.engine

import android.app.ActivityManager
import android.content.Context
import android.os.ParcelFileDescriptor
import java.io.File
import java.util.concurrent.atomic.AtomicInteger
import kotlinx.coroutines.CoroutineStart
import kotlinx.coroutines.awaitCancellation
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import launcher.contracts.Heard
import launcher.contracts.Message
import launcher.contracts.Mind
import launcher.contracts.Problem
import launcher.contracts.Role
import launcher.contracts.Sound
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import launcher.contracts.Use
import launcher.contracts.json
import launcher.contracts.readValues
import org.json.JSONArray
import org.json.JSONObject

/** The phone thinking, listening and speaking by itself, with the models that [model] finds. */
class PhoneMind(private val context: Context, private val model: (Use) -> File?) : Mind {
    private val thinker = Remote(context, ThinkerService::class.java, "The AI", IThinker.Stub::asInterface)
    private val speech = Remote(context, SpeechService::class.java, "Speech", ISpeech.Stub::asInterface)

    override val onPhone get() = true

    override suspend fun answer(messages: List<Message>, tools: List<Tool>, onWords: (String) -> Unit): Message {
        val file = chosen(Use.CHAT).also(::checkFits)
        val listener = object : IWords.Stub() {
            override fun words(text: ByteArray) { text.decodeToString().let { if (!it.startsWith("{")) onWords(it) } }
        }
        val request = requests.incrementAndGet()
        val answer = thinker.use { it.whileWanted(request) { ParcelFileDescriptor.open(file, ParcelFileDescriptor.MODE_READ_ONLY).use { open -> it.answer(request, file.path, open, bytes(messages.map(::json)), bytes(tools.map(::json)), listener) } } }
        return readAnswer(answer.decodeToString(), tools)
    }

    override suspend fun hear(speech: Sound): Heard = this.speech.use {
        val language = arrayOf("")
        val text = shared(speech.samples).use { sound -> it.hear(chosen(Use.HEAR).path, sound, speech.rate, language) }
        Heard(text, language[0])
    }

    override suspend fun speak(text: String, onSound: (Sound) -> Unit) = speech.use {
        val rate = IntArray(1)
        onSound(it.speak(chosen(Use.SPEAK).path, text, rate).use { sound -> Sound(samplesIn(sound), rate[0]) })
    }

    private fun chosen(use: Use) = model(use) ?: throw Problem("There is no model for that on this phone yet. Get one in Settings, Models and voice.")

    /** A model that fills most of the memory would make Android close everything else. */
    private fun checkFits(file: File) {
        val memory = ActivityManager.MemoryInfo().also(context.getSystemService(ActivityManager::class.java)::getMemoryInfo)
        if (file.length() > memory.totalMem / 2) throw Problem("This AI model is too large for your phone's memory. Choose a smaller one.")
        if ("asimddp" !in File("/proc/cpuinfo").readText()) throw Problem("This phone's processor is too old for the AI on the phone.")
    }

    /** Runs [work], and has the engine end [request] the moment nobody wants the answer any more. */
    private suspend fun <T> IThinker.whileWanted(request: Int, work: () -> T): T = coroutineScope {
        val stopper = launch(start = CoroutineStart.UNDISPATCHED) { try { awaitCancellation() } finally { runCatching { stop(request) } } }
        try {
            work()
        } catch (ended: IllegalStateException) {
            ensureActive() // ended because it is no longer wanted: that is no failure
            throw ended
        } finally {
            stopper.cancel()
        }
    }
}

/** Numbers the requests, for as long as the launcher runs. */
private val requests = AtomicInteger()

private fun bytes(list: List<JSONObject>) = JSONArray(list).toString().toByteArray()

/** Reads the engine's answer. Small models sometimes write a call without its marks: that still counts when it names one of the [tools]. */
internal fun readAnswer(answer: String, tools: List<Tool>): Message {
    val json = JSONObject(answer)
    val text = json.optString("content").trim()
    val calls = json.optJSONArray("tool_calls")?.let { calls -> (0 until calls.length()).map { calls.getJSONObject(it).getJSONObject("function") } }.orEmpty()
    val bare = runCatching { JSONObject(text) }.getOrNull()?.takeIf { call -> tools.any { it.name == call.optString("name") } }
    val all = calls + listOfNotNull(bare)
    return Message(Role.ASSISTANT, if (bare == null) text else "", all.mapIndexed { index, call -> ToolCall("call_$index", call.getString("name"), readValues(call.optString("arguments"))) })
}

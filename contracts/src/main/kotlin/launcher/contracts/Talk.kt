package launcher.contracts

enum class Role { SYSTEM, USER, ASSISTANT, TOOL }

/** One message between the person, the model and the tools. [answers] is the id of the call a TOOL message answers. */
data class Message(val role: Role, val text: String, val calls: List<ToolCall> = emptyList(), val answers: String = "")

/** What the model wants done. */
data class ToolCall(val id: String, val tool: String, val values: Map<String, String>)

/** Something the model may ask for. [inputs] maps each name to what it means; those in [optional] may be left out. */
data class Tool(val name: String, val about: String, val inputs: Map<String, String> = emptyMap(), val optional: Set<String> = emptySet())

/** Sound as numbers from -1 to 1, one channel, at [rate] samples a second. */
class Sound(val samples: FloatArray, val rate: Int)

/** What was heard, and in which [language] when that is known. */
data class Heard(val text: String, val language: String = "")

/** Something that thinks, listens and speaks: the server, or the engines on the phone. Both answer the same requests. */
interface Mind {
    /** Whether this is the phone itself: its models are small, so they get fewer tools and shorter instructions. */
    val onPhone: Boolean get() = false

    /** The model's reply to [messages]; [onWords] hears its text so far while it is written. */
    suspend fun answer(messages: List<Message>, tools: List<Tool>, onWords: (String) -> Unit = {}): Message

    suspend fun hear(speech: Sound): Heard

    /** Says [text]; [onSound] gets the sound piece by piece, as soon as there is some. */
    suspend fun speak(text: String, onSound: (Sound) -> Unit)
}

/** What a model can be used for. */
enum class Use { CHAT, HEAR, SPEAK }

data class Model(val id: String, val uses: Set<Use>)

/** A voice on the server. Requests ask for it by [id], and people know it as [name]. It belongs to [model]; one that the person saved there has none, and suits any model that can copy voices. A [needed] one is for a model that stays silent until it is told a voice. */
data class ServerVoice(val id: String, val name: String, val model: String = "", val needed: Boolean = false)

/** The voice to begin with for [model]: the first when it must be told one, else none, which leaves it to the server. */
fun List<ServerVoice>.firstFor(model: String): String = find { it.needed && it.model == model }?.id.orEmpty()

/** A passage found in Knowledge, and the document it is from. */
data class Passage(val text: String, val source: String)

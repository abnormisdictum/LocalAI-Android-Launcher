package launcher.engine

import java.io.File
import launcher.contracts.Problem
import launcher.contracts.Tool
import launcher.contracts.ToolCall
import org.junit.Assert.assertArrayEquals
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class EngineTest {
    @get:Rule val temporary = TemporaryFolder()
    private val tools = listOf(Tool("call", "Call"))

    private fun folder(vararg names: String) = temporary.newFolder().also { folder -> names.forEach { File(folder, it).createNewFile() } }

    @Test fun `reads the engine's tool calls`() {
        val answer = readAnswer("""{"role":"assistant","content":"","tool_calls":[{"type":"function","function":{"name":"call","arguments":"{\"person\":\"Anna\"}"}}]}""", tools)
        assertEquals(listOf(ToolCall("call_0", "call", mapOf("person" to "Anna"))), answer.calls)
    }

    @Test fun `understands a call that a small model wrote without its marks`() {
        val answer = readAnswer("""{"content":"{\"name\": \"call\", \"arguments\": {\"person\": \"Sam\"}}"}""", tools)
        assertEquals(mapOf("person" to "Sam"), answer.calls.single().values)
        assertEquals("", answer.text)
    }

    @Test fun `spells wake words in the model's pieces`() {
        val pieces = pieces(sequenceOf("▁ 20", "▁HE 40", "Y 17", "LU 90", "L 5", "U 28", "N 9", "A 25", "' 13"))
        assertEquals("▁HE Y ▁ LU N A", spell(" hey  Lúna", pieces))
        assertThrows(Problem::class.java) { spell("Hey 2", pieces) }
    }

    @Test fun `other JSON is only text`() = assertEquals("{\"name\": \"Bob\"}", readAnswer("""{"content":"{\"name\": \"Bob\"}"}""", tools).text)

    @Test fun `knows Moonshine and Whisper by their files`() {
        val moonshine = hearing(folder("preprocess.onnx", "encode.int8.onnx", "uncached_decode.int8.onnx", "cached_decode.int8.onnx", "tokens.txt"))
        assertEquals("cached_decode.int8.onnx", File(moonshine.moonshine.cachedDecoder).name)
        assertEquals("encode.int8.onnx", File(moonshine.moonshine.encoder).name)
        val whisper = hearing(folder("base-encoder.int8.onnx", "base-decoder.int8.onnx", "base-tokens.txt"))
        assertEquals("base-decoder.int8.onnx", File(whisper.whisper.decoder).name)
        assertEquals("base-tokens.txt", File(whisper.tokens).name)
    }

    @Test fun `says which file is missing`() {
        assertThrows(IllegalStateException::class.java) { speaking(folder("tts.json")) }
    }

    @Test fun `sound crosses between processes unchanged`() {
        val sound = floatArrayOf(0f, 0.5f, -1f)
        assertArrayEquals(sound, samplesIn(shared(sound)), 0f)
    }
}

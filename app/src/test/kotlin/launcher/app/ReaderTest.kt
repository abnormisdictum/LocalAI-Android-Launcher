package launcher.app

import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.supervisorScope
import kotlinx.coroutines.withTimeout
import kotlinx.coroutines.yield
import launcher.contracts.Problem
import org.junit.Assert.assertEquals
import org.junit.Test

class ReaderTest {
    private val said = mutableListOf<String>()

    private fun reading(say: suspend (Flow<String>) -> Unit = { it.collect(said::add) }, test: suspend (Reader) -> Unit) = runBlocking { withTimeout(5_000) { supervisorScope { test(Reader(this, say)) } } }

    @Test fun `says a sentence as soon as the next one begins`() = reading { reader ->
        reader.read("It is")
        reader.read("It is noon. And")
        repeat(5) { yield() }
        assertEquals(listOf("It is noon."), said)
        reader.finish("It is noon. And sunny.")
        assertEquals(listOf("It is noon.", "And sunny."), said)
    }

    @Test fun `begins at the first pause, and says every word once however the answer grows`() = reading { reader ->
        val answer = "Tomorrow will be mostly sunny, with some rain in the evening. Take a coat."
        answer.indices.forEach { reader.read(answer.take(it)); if (it == 35) { repeat(5) { yield() }; assertEquals(listOf("Tomorrow will be mostly sunny,"), said) } }
        reader.finish(answer)
        assertEquals(answer, said.joinToString(" "))
    }

    @Test fun `says each sentence once, also in the next step of an answer`() = reading { reader ->
        reader.read("Let me look. I")
        reader.finish("Let me look. I will.")
        reader.read("You are free. All")
        reader.finish("You are free. All day.")
        assertEquals(listOf("Let me look.", "I will.", "You are free.", "All day."), said)
    }

    @Test fun `returns only when all was heard`() {
        val heard = CompletableDeferred<Unit>()
        var done = false
        reading({ words -> words.collect { heard.await() }; done = true }) { reader ->
            reader.read("One. Two")
            heard.complete(Unit)
            reader.finish("One. Two.")
            assertEquals(true, done)
        }
    }

    @Test fun `without words there is no speech`() = reading({ error("not asked") }) { it.finish("") }

    @Test fun `a voice that fails is told, and stops nothing`() = reading({ throw Problem("No voice") }) { reader ->
        reader.finish("One.")
        reader.finish("Two.")
        assertEquals("No voice", reader.problem?.message)
    }
}

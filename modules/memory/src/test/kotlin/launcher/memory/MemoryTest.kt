package launcher.memory

import java.io.File
import launcher.contracts.Problem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertThrows
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class MemoryTest {
    @get:Rule val folder = TemporaryFolder()
    private val memory by lazy { Memory(File(folder.root, "deep/memory.md")) }

    @Test fun `is empty at first and then keeps what it is given`() {
        assertEquals("", memory.read())
        memory.keep("- Likes tea")
        assertEquals("- Likes tea", memory.read())
    }

    @Test fun `adds a note as one line`() {
        assertEquals("- Likes tea\n- Boiler service by 14 February", memory.with("- Likes tea\n", "Boiler service\nby 14 February"))
        assertEquals("- First", memory.with("", "First"))
    }

    @Test fun `refuses more than the server takes`() {
        assertThrows(Problem::class.java) { memory.with("x".repeat(16 * 1024), "more") }
    }
}

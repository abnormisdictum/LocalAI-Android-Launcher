package launcher.chats

import launcher.contracts.Line
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ChatsTest {
    @get:Rule val folder = TemporaryFolder()
    private val chats by lazy { Chats(folder.root) }
    private val later = Chats.QUIET_MS + 1_000

    @Test fun `goes on with a chat until it has been quiet for ten minutes`() {
        val chat = chats.add(chats.current(0), Line(true, "Hi", 1_000))
        assertEquals(chat, Chats(folder.root).current(2_000))
        assertNotEquals(chat.id, chats.current(later).id)
    }

    @Test fun `copies a chat once, when it is over`() {
        val chat = chats.add(chats.current(0), Line(true, "Hi", 1_000))
        assertTrue(chats.toCopy(2_000).isEmpty())
        assertEquals(listOf(chat), chats.toCopy(later))
        chats.save(chat.copy(remoteId = "r", copied = true))
        assertTrue(chats.toCopy(later).isEmpty())
    }

    @Test fun `never adds to a chat that is on the server already`() {
        val chat = chats.add(chats.current(0), Line(true, "Hi", 1_000)).copy(remoteId = "r")
        chats.save(chat)
        assertNotEquals(chat.id, chats.current(2_000).id)
    }

    @Test fun `a broken file doesn't stop the others`() {
        val chat = chats.add(chats.current(0), Line(true, "Hi", 1_000))
        folder.newFile("bad.json").writeText("{")
        assertEquals(chat, chats.current(2_000))
    }

    @Test fun `keeps only the latest copied chats`() {
        repeat(25) { chats.save(chats.add(launcher.contracts.Chat("c$it"), Line(true, "Hi", it.toLong())).copy(copied = true)) }
        assertEquals(20, folder.root.listFiles()!!.size)
    }
}

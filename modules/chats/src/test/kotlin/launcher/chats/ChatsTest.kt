package launcher.chats

import launcher.contracts.Line
import launcher.contracts.ServerChat
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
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
        chats.save(chat.copy(copied = true))
        assertTrue(chats.toCopy(later).isEmpty())
    }

    @Test fun `never adds to a chat that is on the server already`() {
        val chat = chats.add(chats.current(0), Line(true, "Hi", 1_000)).copy(copied = true)
        chats.save(chat)
        assertNotEquals(chat.id, chats.current(2_000).id)
    }

    @Test fun `remembers the chat on the server and what belongs in it`() {
        assertNull(chats.onServer())
        val chat = ServerChat("s", listOf(Line(true, "Hi", 0, command = true), Line(false, "Hello", 1_000)), "old", placed = true)
        chats.keep(chat)
        assertEquals(chat, Chats(folder.root).onServer())
        assertTrue(chats.belong(listOf(Line(true, "Again", 14 * 60_000)), chat, 15))
        assertFalse(chats.belong(listOf(Line(true, "Again", 15 * 60_000)), chat, 15))
        assertTrue(chats.toCopy(later).isEmpty())
        chats.forgetServer()
        assertNull(chats.onServer())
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

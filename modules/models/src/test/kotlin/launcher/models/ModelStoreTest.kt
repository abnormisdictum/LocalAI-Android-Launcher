package launcher.models

import java.io.File
import launcher.contracts.Problem
import launcher.contracts.Use
import org.apache.commons.compress.archivers.tar.TarArchiveEntry
import org.apache.commons.compress.archivers.tar.TarArchiveOutputStream
import org.apache.commons.compress.compressors.bzip2.BZip2CompressorOutputStream
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertThrows
import org.junit.Assert.assertTrue
import org.junit.Rule
import org.junit.Test
import org.junit.rules.TemporaryFolder

class ModelStoreTest {
    @get:Rule val temporary = TemporaryFolder()
    private val folder by lazy { File(temporary.root, "models") }
    private val store by lazy { ModelStore(folder) }

    private fun part(text: String) = store.partOf("https://a.example/$text").apply { writeText(text) }

    private fun archive(vararg names: String) = store.partOf("archive").also { file ->
        TarArchiveOutputStream(BZip2CompressorOutputStream(file.outputStream())).use { tar ->
            names.forEach { name -> tar.putArchiveEntry(TarArchiveEntry(name, true).apply { size = 1 }); tar.write(1); tar.closeArchiveEntry() }
        }
    }

    private val ears = arrayOf("m/tokens.txt", "m/encode.int8.onnx", "m/encode.onnx", "m/uncached_decode.int8.onnx", "m/test_wavs/0.wav")

    @Test fun `keeps an AI model, and a new one takes its place`() {
        assertEquals(Use.CHAT, store.keep(part("GGUF one"), "One.gguf", ""))
        store.keep(part("GGUF two"), "Two", "")
        assertEquals("GGUF two", store.file(Use.CHAT)!!.readText())
        assertEquals(listOf("Two"), store.kept().map { it.name })
        store.remove(Use.CHAT)
        assertNull(store.file(Use.CHAT))
    }

    @Test fun `a file with another fingerprint is deleted, and what was there stays`() {
        store.keep(part("GGUF one"), "One", printOf(part("GGUF one")))
        val wrong = part("GGUF two")
        assertThrows(Problem::class.java) { store.keep(wrong, "Two", "0".repeat(64)) }
        assertFalse(wrong.exists())
        assertEquals("One", store.kept().single().name)
    }

    @Test fun `unpacks a speech model without its examples and larger twins`() {
        assertEquals(Use.HEAR, store.keep(archive(*ears), "Ears", ""))
        assertEquals(setOf("tokens.txt", "encode.int8.onnx", "uncached_decode.int8.onnx"), store.file(Use.HEAR)!!.list()!!.toSet())
    }

    @Test fun `knows a voice`() = assertEquals(Use.SPEAK, store.keep(archive("v/tts.json", "v/vocoder.int8.onnx", "v/voice.bin"), "Voice", ""))

    @Test fun `an archive can't write outside its folder`() {
        assertThrows(Problem::class.java) { store.keep(archive(*ears, "m/../../../evil"), "Ears", "") }
        assertFalse(File(temporary.root, "evil").exists())
        assertTrue(store.kept().isEmpty())
    }

    @Test fun `a name can't lead to another folder`() {
        store.keep(part("GGUF x"), "../../evil", "")
        assertEquals(File(folder, "CHAT"), store.file(Use.CHAT)!!.parentFile)
    }

    @Test fun `refuses what is no model`() {
        listOf("<html>", "", "BZh nonsense").forEach { text -> assertThrows(Problem::class.java) { store.keep(part("x").apply { writeText(text) }, "x", "") } }
        assertThrows(Problem::class.java) { store.keep(archive("m/readme.txt"), "x", "") }
        assertTrue(store.kept().isEmpty())
    }

    @Test fun `a stopped download stays for a week`() {
        val one = part("one")
        assertEquals("one", store.partOf("https://a.example/one").readText())
        part("two")
        assertTrue(one.exists())
        one.setLastModified(System.currentTimeMillis() - 8 * 24 * 60 * 60_000L)
        part("three")
        assertFalse(one.exists())
    }

    @Test fun `every offer can be checked or comes from where a fingerprint is sent along`() = OFFERS.forEach {
        assertTrue(it.name, it.print.length == 64 || it.link.startsWith("https://huggingface.co/"))
    }
}

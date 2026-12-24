package launcher.downloads

import java.io.File
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import kotlinx.coroutines.test.TestScope
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import launcher.contracts.Download
import launcher.contracts.Offer
import launcher.contracts.Problem
import launcher.contracts.Use
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class DownloadsTest {
    private var list = emptyList<Download>()
    private val file = File.createTempFile("downloads", "").apply { delete() }
    private val downloads = Downloads(file) { change -> list = change(list) }
    private val names get() = list.map { it.offer.name }
    private val going get() = list.filter { it.started && it.problem.isEmpty() }.map { it.offer.name }

    /** A download that ends when told to. */
    private inner class Slow(name: String) {
        val offer = Offer(name, "https://a.example/$name")
        val end = CompletableDeferred<Unit>()
        fun begin(scope: TestScope): Job = scope.launch { downloads.bring(offer) { onBytes -> onBytes(1, 2); end.await() } }.also { scope.runCurrent() }
    }

    @Test fun `brings one after the other, in the order they were asked for`() = runTest {
        val all = listOf("a", "b", "c").map(::Slow).onEach { it.begin(this) }
        assertEquals(listOf("a", "b", "c"), names)
        assertEquals(1L to 2L, list.first().let { it.bytes to it.whole })
        all.forEach { assertEquals(listOf(it.offer.name), going); it.end.complete(Unit); runCurrent() }
        assertTrue(list.isEmpty())
    }

    @Test fun `any of them can be stopped, and the others go on`() = runTest {
        val (a, b, c) = listOf("a", "b", "c").map(::Slow).onEach { it.begin(this) }
        downloads.stop(b.offer)
        runCurrent()
        assertEquals(listOf("a", "c"), names)
        downloads.stop(a.offer)
        runCurrent()
        assertEquals(listOf("c"), going)
        c.end.complete(Unit)
    }

    @Test fun `what goes wrong stays in the list until it is tried again or removed`() = runTest {
        val (a, b) = listOf("a", "b").map(::Slow).onEach { it.begin(this) }
        a.end.completeExceptionally(Problem("No network."))
        runCurrent()
        assertEquals("No network.", list.first().problem)
        assertEquals(listOf("b"), going)
        val again = Slow("a").apply { begin(this@runTest) }
        assertEquals(listOf("b", "a"), names)
        b.end.complete(Unit)
        again.end.completeExceptionally(Problem("Still none."))
        runCurrent()
        downloads.stop(a.offer)
        assertTrue(list.isEmpty())
    }

    @Test fun `the same one is not added twice`() = runTest {
        val a = Slow("a").apply { begin(this@runTest) }
        Slow("a").begin(this)
        assertEquals(listOf("a"), names)
        a.end.complete(Unit)
    }

    @Test fun `knows after a restart what was still to come`() = runTest {
        val whole = Offer("Qwen", "https://a.example/q", "Thinks", Use.CHAT, 7, "f".repeat(64))
        val all = listOf("a", "b", "c").map(::Slow).onEach { it.begin(this) }
        val job = launch { downloads.bring(whole) {} }
        runCurrent()
        downloads.stop(all[1].offer)
        all[0].end.complete(Unit)
        runCurrent()
        assertEquals(listOf(all[2].offer, whole), Downloads(file) {}.unfinished())
        all[2].end.completeExceptionally(Problem("No network."))
        job.join()
        assertEquals(listOf(all[2].offer), Downloads(file) {}.unfinished())
    }

    @Test fun `a picked file isn't remembered, and a damaged list is an empty one`() = runTest {
        val end = CompletableDeferred<Unit>()
        launch { downloads.bring(Offer("Picked", "")) { end.await() } }
        runCurrent()
        assertTrue(downloads.unfinished().isEmpty())
        end.complete(Unit)
        file.writeText("[{")
        assertTrue(downloads.unfinished().isEmpty())
    }
}

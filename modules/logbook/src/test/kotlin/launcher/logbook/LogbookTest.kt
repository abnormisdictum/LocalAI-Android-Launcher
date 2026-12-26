package launcher.logbook

import android.app.Application
import android.content.Intent
import android.net.Uri
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class LogbookTest {
    private val app = RuntimeEnvironment.getApplication() as Application
    private var verbose = false
    private val log = Logbook(app, { verbose }, { listOf("s3cret", "") })

    @Test fun `notes small steps only when asked to`() {
        log.detail("one")
        verbose = true
        log.detail("two")
        assertFalse("one" in log.read())
        assertTrue("two" in log.read())
    }

    @Test fun `keeps notes for the next start, without secrets`() {
        log.note("Key s3cret", IllegalStateException("s3cret broke"))
        val later = Logbook(app, { false }, { emptyList() }).read()
        assertTrue("Key [hidden]" in later && "IllegalStateException: [hidden] broke" in later)
        assertFalse("s3cret" in later)
    }

    @Test fun `notes a crash, and leaves the rest to Android`() {
        val before = Thread.getDefaultUncaughtExceptionHandler()
        var passedOn = false
        try {
            Thread.setDefaultUncaughtExceptionHandler { _, _ -> passedOn = true }
            log.watchCrashes()
            Thread { error("no owner") }.apply { start(); join() }
        } finally {
            Thread.setDefaultUncaughtExceptionHandler(before)
        }
        assertTrue(passedOn && "crashed" in log.read() && "no owner" in log.read())
    }

    @Test fun `shares a file that the chosen app may read`() {
        log.note("Hello")
        log.share()
        val send = shadowOf(app).nextStartedActivity.getParcelableExtra(Intent.EXTRA_INTENT, Intent::class.java)!!
        assertTrue(send.flags and Intent.FLAG_GRANT_READ_URI_PERMISSION != 0)
        val link = send.getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)!!
        assertEquals("content", link.scheme)
        assertTrue("Hello" in app.contentResolver.openInputStream(link)!!.reader().readText())
    }

    @Test fun `stays small, and can be cleared`() {
        repeat(5) { log.note("x".repeat(900_000)) }
        assertTrue(app.filesDir.listFiles()!!.sumOf { it.length() } < 4_000_000)
        log.clear()
        assertFalse("xxx" in log.read())
    }
}

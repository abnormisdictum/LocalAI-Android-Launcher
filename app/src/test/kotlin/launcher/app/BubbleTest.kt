package launcher.app

import android.os.Looper
import android.view.ViewGroup
import android.view.WindowManager
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWindowManagerImpl

/** The bubble's window as Android makes it. Compose's own test rule would hide what is missing there, so this does without. */
@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class BubbleTest {
    private val app = RuntimeEnvironment.getApplication() as LauncherApp

    @Test fun `the bubble draws itself in a window without an activity`() {
        app.modules.bubble.use { it.show() }
        shadowOf(Looper.getMainLooper()).idle()
        val frame = Shadow.extract<ShadowWindowManagerImpl>(app.getSystemService(WindowManager::class.java)).views.single() as ViewGroup
        assertTrue("nothing is drawn", frame.width > 0 && frame.height > 0)
    }
}

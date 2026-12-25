package launcher.bubble

import android.view.Gravity
import android.view.MotionEvent
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.RuntimeEnvironment
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowWindowManagerImpl

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35], qualifiers = "w411dp-h891dp-mdpi")
class BubbleTest {
    private val context = RuntimeEnvironment.getApplication()
    private val windows = Shadow.extract<ShadowWindowManagerImpl>(context.getSystemService(WindowManager::class.java))
    private val sides = mutableListOf<Boolean>()
    private var taps = 0
    private val bubble = Bubble(context, sides::add) { window -> window.addView(View(context).apply { minimumWidth = 60; minimumHeight = 60; setOnClickListener { taps++ } }) }

    private fun floating() = windows.views.single() as ViewGroup

    private fun touch(kind: Int, x: Float, y: Float) = floating().run { MotionEvent.obtain(0, 0, kind, x, y, 0).let { dispatchTouchEvent(it) } }

    @Test fun `is there once, and gone afterwards`() {
        repeat(2) { bubble.show() }
        floating()
        repeat(2) { bubble.hide() }
        assertTrue(windows.views.isEmpty())
    }

    @Test fun `follows the finger, and goes to the nearer side`() {
        bubble.show()
        val place = floating().layoutParams as WindowManager.LayoutParams
        val before = place.y
        touch(MotionEvent.ACTION_DOWN, 390f, 300f)
        touch(MotionEvent.ACTION_MOVE, 340f, 340f) // From here on it is a drag, and not a tap.
        touch(MotionEvent.ACTION_MOVE, 100f, 400f)
        assertEquals(before + 100, place.y)
        touch(MotionEvent.ACTION_UP, 100f, 400f)
        assertEquals(listOf(true), sides)
        assertEquals(Gravity.TOP or Gravity.LEFT, place.gravity)
        assertEquals(0, taps)
    }
}

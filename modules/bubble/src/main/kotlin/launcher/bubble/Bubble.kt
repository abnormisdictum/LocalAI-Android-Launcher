package launcher.bubble

import android.content.Context
import android.graphics.PixelFormat
import android.view.Gravity
import android.view.View
import android.view.ViewGroup
import android.view.WindowManager
import android.view.WindowManager.LayoutParams

/** Floats over other apps what [fill] puts into its window, where the person drags it. What it shows isn't its business. Use it on the screen's thread. */
class Bubble(private val context: Context, private val onSide: (left: Boolean) -> Unit, private val fill: (ViewGroup) -> Unit) {
    private val windows = context.getSystemService(WindowManager::class.java)
    private val place = LayoutParams(LayoutParams.WRAP_CONTENT, LayoutParams.WRAP_CONTENT, LayoutParams.TYPE_APPLICATION_OVERLAY, LayoutParams.FLAG_NOT_FOCUSABLE, PixelFormat.TRANSLUCENT).apply {
        gravity = Gravity.TOP or Gravity.RIGHT
        y = context.resources.displayMetrics.heightPixels / 3
    }
    private var shown: View? = null

    fun show() {
        if (shown != null) return
        val frame = Draggable(context, ::move, ::settle).also(fill)
        windows.addView(frame, place)
        shown = frame
    }

    fun hide() {
        shown?.let(windows::removeView)
        shown = null
    }

    private fun move(right: Int, down: Int) {
        place.x = (place.x + if (isLeft()) right else -right).coerceAtLeast(0)
        place.y = (place.y + down).coerceIn(0, context.resources.displayMetrics.heightPixels)
        shown?.let { windows.updateViewLayout(it, place) }
    }

    /** Goes to the nearer side, so that it covers as little as possible. */
    private fun settle(fingerAt: Float) {
        val left = fingerAt < context.resources.displayMetrics.widthPixels / 2
        place.gravity = Gravity.TOP or if (left) Gravity.LEFT else Gravity.RIGHT
        place.x = 0
        shown?.let { windows.updateViewLayout(it, place) }
        onSide(left)
    }

    private fun isLeft() = place.gravity and Gravity.HORIZONTAL_GRAVITY_MASK == Gravity.LEFT
}

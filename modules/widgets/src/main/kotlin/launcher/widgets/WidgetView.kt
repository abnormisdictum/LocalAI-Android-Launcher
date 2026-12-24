package launcher.widgets

import android.annotation.SuppressLint
import android.appwidget.AppWidgetHostView
import android.content.Context
import android.os.Build
import android.os.Bundle
import android.util.SizeF
import android.view.GestureDetector
import android.view.MotionEvent

/** One widget on the screen. It tells the widget's app how large it is, and notices a long press anywhere on it. */
internal class WidgetView(context: Context) : AppWidgetHostView(context) {
    var longPressed: () -> Unit = {}

    private val gestures = GestureDetector(context, object : GestureDetector.SimpleOnGestureListener() {
        override fun onLongPress(at: MotionEvent) {
            letGo(at)
            longPressed()
        }
    })

    /** The widget gets every touch too, so that its buttons and lists work. */
    @SuppressLint("ClickableViewAccessibility")
    override fun dispatchTouchEvent(touch: MotionEvent): Boolean {
        gestures.onTouchEvent(touch)
        super.dispatchTouchEvent(touch)
        return true
    }

    /** Takes the touch back from the widget, so that a long press doesn't press a button too. */
    private fun letGo(at: MotionEvent) {
        val cancel = MotionEvent.obtain(at).apply { action = MotionEvent.ACTION_CANCEL }
        super.dispatchTouchEvent(cancel)
        cancel.recycle()
    }

    override fun onSizeChanged(wide: Int, tall: Int, wideBefore: Int, tallBefore: Int) {
        super.onSizeChanged(wide, tall, wideBefore, tallBefore)
        val density = resources.displayMetrics.density
        post { tellSize(wide / density, tall / density) }
    }

    private fun tellSize(wide: Float, tall: Float) =
        if (Build.VERSION.SDK_INT >= 31) updateAppWidgetSize(Bundle(), listOf(SizeF(wide, tall)))
        else @Suppress("DEPRECATION") updateAppWidgetSize(null, wide.toInt(), tall.toInt(), wide.toInt(), tall.toInt())
}

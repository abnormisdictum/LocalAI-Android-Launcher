package launcher.bubble

import android.annotation.SuppressLint
import android.content.Context
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.widget.FrameLayout
import kotlin.math.hypot

/** Tells how far a finger drags it, and where the finger lets go. Taps go to what is inside. */
@SuppressLint("ViewConstructor") // It is only ever made in code.
internal class Draggable(context: Context, private val onDrag: (right: Int, down: Int) -> Unit, private val onLetGo: (x: Float) -> Unit) : FrameLayout(context) {
    private val slop = ViewConfiguration.get(context).scaledTouchSlop
    private var x0 = 0f
    private var y0 = 0f

    init {
        // Another app that covers the bubble can't make the person tap a yes unseen.
        filterTouchesWhenObscured = true
    }

    override fun onInterceptTouchEvent(event: MotionEvent): Boolean {
        if (event.actionMasked == MotionEvent.ACTION_DOWN) from(event)
        return event.actionMasked == MotionEvent.ACTION_MOVE && hypot(event.rawX - x0, event.rawY - y0) > slop
    }

    @SuppressLint("ClickableViewAccessibility") // Dragging does nothing that a tap would.
    override fun onTouchEvent(event: MotionEvent): Boolean {
        when (event.actionMasked) {
            MotionEvent.ACTION_MOVE -> { onDrag((event.rawX - x0).toInt(), (event.rawY - y0).toInt()); from(event) }
            MotionEvent.ACTION_UP, MotionEvent.ACTION_CANCEL -> onLetGo(event.rawX)
        }
        return true
    }

    private fun from(event: MotionEvent) {
        x0 = event.rawX
        y0 = event.rawY
    }
}

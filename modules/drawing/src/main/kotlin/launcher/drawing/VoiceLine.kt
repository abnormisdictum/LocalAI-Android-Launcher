package launcher.drawing

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.sin

/** The launcher's own mark: a line that lies nearly still, and swells with the voice while it [listens]. */
@Composable
internal fun VoiceLine(listens: Boolean, loudness: Float) {
    val swell by animateFloatAsState(if (listens) (0.25f + loudness * 8).coerceAtMost(1f) else 0.1f, label = "swell")
    val colour = LocalPalette.current.accent
    Canvas(Modifier.fillMaxWidth().height(56.dp)) {
        val path = Path()
        for (step in 0..STEPS) {
            val at = step / STEPS.toFloat()
            val point = Offset(at * size.width, size.height / 2 * (1 + swell * height(at)))
            if (step == 0) path.moveTo(point.x, point.y) else path.lineTo(point.x, point.y)
        }
        drawPath(path, colour, style = Stroke(2.5.dp.toPx(), cap = StrokeCap.Round))
    }
}

/** Two waves together, highest in the middle and flat at both ends. */
private fun height(at: Float): Float {
    val middle = exp(-18 * (at - 0.5f) * (at - 0.5f))
    return middle * (0.6f * sin(at * 14 * PI.toFloat()) + 0.35f * sin(at * 23 * PI.toFloat() + 1))
}

private const val STEPS = 120

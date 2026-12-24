package launcher.drawing

import android.animation.ValueAnimator
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.withInfiniteAnimationFrameMillis
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.unit.dp
import kotlin.math.PI
import kotlin.math.log10
import kotlin.math.sin

/** The launcher's own mark: a line that lies still, and becomes waves that travel and swell with the voice while it [listens]. */
@Composable
internal fun VoiceLine(listens: Boolean, loudness: Float) {
    val swell by animateFloatAsState(if (listens) 0.12f + 0.88f * level(loudness) else 0.06f, label = "swell")
    val height by animateDpAsState(if (listens) 112.dp else 48.dp, label = "height")
    val travelled by travelled(listens, swell)
    val colour = LocalPalette.current.accent
    Canvas(Modifier.fillMaxWidth().height(height)) {
        WAVES.forEach { wave -> drawPath(path(wave, travelled, swell, size), colour, wave.strength, Stroke((wave.width * (1 + swell)).dp.toPx(), cap = StrokeCap.Round)) }
    }
}

/** How far the waves have come: faster the louder it is, and not at all when nobody is heard or the phone is set to show no animations. */
@Composable
private fun travelled(listens: Boolean, swell: Float) = remember { mutableFloatStateOf(0f) }.also { way ->
    val speed by rememberUpdatedState(0.002f + 0.008f * swell)
    LaunchedEffect(listens) {
        if (!listens || !ValueAnimator.areAnimatorsEnabled()) return@LaunchedEffect
        var before = withInfiniteAnimationFrameMillis { it }
        while (true) withInfiniteAnimationFrameMillis { now -> way.floatValue += (now - before) * speed; before = now }
    }
}

/** [loudness] as an ear hears it, from 0 for a quiet room to 1 for a clear voice. A voice is far quieter than the loudest sound a microphone can take. */
internal fun level(loudness: Float): Float = if (loudness <= 0f) 0f else ((20 * log10(loudness) - QUIET_DB) / (CLEAR_DB - QUIET_DB)).coerceIn(0f, 1f)

/** One of the lines that make up the mark: how many [turns] it has, which way and how fast it [goes], how high, wide and strong it is. */
private class Wave(val turns: Float, val goes: Float, val high: Float, val width: Float, val strength: Float)

private fun path(wave: Wave, travelled: Float, swell: Float, size: Size) = Path().apply {
    for (step in 0..STEPS) {
        val at = step / STEPS.toFloat()
        val y = size.height / 2 * (1 + 0.9f * swell * wave.high * middle(at) * sin(at * wave.turns * 2 * PI.toFloat() + travelled * wave.goes))
        if (step == 0) moveTo(0f, y) else lineTo(at * size.width, y)
    }
}

/** 0 at both ends and 1 in the middle, so that every wave grows out of the line. */
private fun middle(at: Float): Float = sin(at * PI.toFloat()).let { it * it }

private val WAVES = listOf(Wave(2f, -0.6f, 1f, 6f, 0.18f), Wave(4.5f, 0.8f, 0.6f, 2f, 0.4f), Wave(3f, -1f, 0.85f, 2.5f, 1f))
private const val STEPS = 120
private const val QUIET_DB = -50f
private const val CLEAR_DB = -18f

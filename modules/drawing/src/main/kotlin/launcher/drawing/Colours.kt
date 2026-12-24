package launcher.drawing

import android.content.Context
import android.os.Build
import androidx.compose.material3.ColorScheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.material3.dynamicDarkColorScheme
import androidx.compose.material3.dynamicLightColorScheme
import androidx.compose.material3.lightColorScheme
import androidx.compose.ui.graphics.Color
import launcher.contracts.Theme

/** A theme is these seven colours: the ground, what lies on it, words, softer words, thin lines, and the accent with the words on it. */
internal data class Palette(val ground: Color, val surface: Color, val ink: Color, val soft: Color, val line: Color, val accent: Color, val onAccent: Color)

internal val LIGHT = Palette(Color(0xFFDFE6E8), Color(0xFFF5F8F8), Color(0xFF10222B), Color(0xFF43555D), Color(0xFFBCC9CD), Color(0xFFB0370B), Color.White)
internal val DARK = Palette(Color(0xFF131F25), Color(0xFF22323A), Color(0xFFE8EFF1), Color(0xFFAEBEC5), Color(0xFF3A4C55), Color(0xFFFF9468), Color(0xFF131F25))
internal val BLACK = Palette(Color.Black, Color(0xFF161D21), Color(0xFFE8EFF1), Color(0xFFAEBEC5), Color(0xFF333F45), Color(0xFFFF9468), Color.Black)
internal val HIGH_CONTRAST = Palette(Color.White, Color.White, Color.Black, Color.Black, Color.Black, Color(0xFF7A2300), Color.White)

internal fun palette(theme: Theme, phoneIsDark: Boolean, context: Context): Palette = when (theme) {
    Theme.FOLLOW_PHONE -> if (phoneIsDark) DARK else LIGHT
    Theme.LIGHT -> LIGHT
    Theme.DARK -> DARK
    Theme.BLACK -> BLACK
    Theme.HIGH_CONTRAST -> HIGH_CONTRAST
    Theme.WALLPAPER -> if (Build.VERSION.SDK_INT >= 31) wallpaper(phoneIsDark, context) else palette(Theme.FOLLOW_PHONE, phoneIsDark, context)
}

@androidx.annotation.RequiresApi(31)
private fun wallpaper(dark: Boolean, context: Context) = (if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context))
    .let { Palette(it.surface, it.surfaceContainerHigh, it.onSurface, it.onSurfaceVariant, it.outlineVariant, it.primary, it.onPrimary) }

/** Whether [palette] is a dark one, for the colour of Android's status bar icons. */
internal fun isDark(palette: Palette) = palette.ground.red + palette.ground.green + palette.ground.blue < 1.5f

/** [palette] for Material's own parts, such as switches and text fields. */
internal fun scheme(palette: Palette): ColorScheme = (if (isDark(palette)) darkColorScheme() else lightColorScheme()).copy(
    primary = palette.accent, onPrimary = palette.onAccent, background = palette.ground, onBackground = palette.ink,
    surface = palette.ground, onSurface = palette.ink, surfaceVariant = palette.surface, onSurfaceVariant = palette.soft,
    surfaceContainerHighest = palette.surface, surfaceContainerHigh = palette.surface, surfaceContainer = palette.surface, surfaceContainerLow = palette.surface,
    outline = palette.soft, outlineVariant = palette.line, error = palette.accent, onError = palette.onAccent,
)

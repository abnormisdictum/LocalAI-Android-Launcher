package launcher.drawing

import android.graphics.drawable.Drawable
import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.Image
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Shape
import androidx.compose.ui.graphics.asImageBitmap
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.graphics.drawable.toBitmap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import launcher.contracts.App
import launcher.contracts.Event

internal val LocalPalette = compositionLocalOf { LIGHT }

/** Where app icons come from. */
internal val LocalAppIcons = compositionLocalOf<(App) -> Drawable?> { { null } }

/** Something that lies on the ground, in [shape]. Where a theme gives it the ground's own colour, a line shows its edge. */
@Composable
internal fun Modifier.raised(shape: Shape): Modifier {
    val colours = LocalPalette.current
    return clip(shape).background(colours.surface).then(if (colours.surface == colours.ground) Modifier.border(1.5.dp, colours.line, shape) else Modifier)
}

/** A round button with an [icon] that is [named] for screen readers; [strong] in the accent colour. */
@Composable
internal fun RoundButton(icon: ImageVector, named: String, strong: Boolean = false, onClick: () -> Unit) {
    val colours = LocalPalette.current
    Box(
        Modifier.size(52.dp).clip(CircleShape).background(if (strong) colours.accent else colours.ground.copy(alpha = 0f))
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = named },
        contentAlignment = Alignment.Center,
    ) { Icon(icon, null, tint = if (strong) colours.onAccent else colours.ink) }
}

/** A wide button; [strong] in the accent colour, otherwise an outline. */
@Composable
internal fun WideButton(text: String, modifier: Modifier = Modifier, strong: Boolean = false, onClick: () -> Unit) {
    val colours = LocalPalette.current
    val shape = RoundedCornerShape(26.dp)
    Box(
        modifier.heightIn(min = 52.dp).clip(shape).then(if (strong) Modifier.background(colours.accent) else Modifier.border(1.5.dp, colours.soft, shape))
            .clickable(role = Role.Button, onClick = onClick).padding(horizontal = 20.dp, vertical = 12.dp),
        contentAlignment = Alignment.Center,
    ) { Text(text, style = Type.button, textAlign = TextAlign.Center, color = if (strong) colours.onAccent else colours.ink) }
}

/** A page with a [title] and a way back, which scrolls. */
@Composable
internal fun PageOf(title: String, onBack: () -> Unit, content: @Composable ColumnScope.() -> Unit) {
    Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 24.dp).padding(bottom = 32.dp), Arrangement.spacedBy(16.dp)) {
        Row(Modifier.padding(top = 12.dp), verticalAlignment = Alignment.CenterVertically) { RoundButton(Icons.back, "Back", onClick = onBack) }
        Text(title, Modifier.semantics { heading() }, style = Type.title, color = LocalPalette.current.ink)
        content()
    }
}

/** A row of a settings page: what it is, how it stands now, and something to its right. */
@Composable
internal fun SettingRow(title: String, detail: String, onClick: () -> Unit, right: @Composable () -> Unit = {}) {
    Column {
        Row(Modifier.fillMaxWidth().clickable(onClick = onClick).heightIn(min = 64.dp).padding(vertical = 10.dp), Arrangement.spacedBy(16.dp), Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.strong, color = LocalPalette.current.ink)
                if (detail.isNotEmpty()) Text(detail, style = Type.small, color = LocalPalette.current.soft)
            }
            right()
        }
        HorizontalDivider(color = LocalPalette.current.line)
    }
}

/** The heading of a part of a page. */
@Composable
internal fun Title(text: String) = Text(text, Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)

@Composable
internal fun Words(text: String) = Text(text, style = Type.body, color = LocalPalette.current.soft)

/** The app's own icon, loaded off the main thread; its first letter until then or when it has none. */
@Composable
internal fun AppIcon(app: App, size: Int) {
    val icons = LocalAppIcons.current
    val icon by produceState<ImageBitmap?>(null, app, icons) { value = withContext(Dispatchers.IO) { icons(app)?.toBitmap(ICON_PIXELS, ICON_PIXELS)?.asImageBitmap() } }
    Box(Modifier.size(size.dp).raised(CircleShape), contentAlignment = Alignment.Center) {
        icon?.let { Image(it, null, Modifier.fillMaxSize()) } ?: Text(app.label.take(1).uppercase(), style = Type.strong, color = LocalPalette.current.soft)
    }
}

/** An app as its icon with the name below: a tap opens it, a long press shows more. */
@OptIn(ExperimentalFoundationApi::class)
@Composable
internal fun AppTile(app: App, size: Int, modifier: Modifier, on: (Event) -> Unit) {
    Column(modifier.combinedClickable(onLongClickLabel = "More", onLongClick = { on(Event.LongPress(app)) }) { on(Event.Open(app)) }, Arrangement.spacedBy(6.dp), Alignment.CenterHorizontally) {
        AppIcon(app, size)
        Text(app.label, style = Type.small, color = LocalPalette.current.ink, maxLines = 1, overflow = TextOverflow.Ellipsis, textAlign = TextAlign.Center)
    }
}

private const val ICON_PIXELS = 144

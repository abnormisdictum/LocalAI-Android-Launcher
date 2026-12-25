package launcher.drawing

import android.app.Activity
import android.graphics.drawable.Drawable
import android.view.View as AndroidView
import androidx.compose.foundation.background
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.imePadding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.material3.MaterialTheme
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.SideEffect
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.core.view.WindowCompat
import launcher.contracts.App
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.PlacedWidget
import launcher.contracts.View

/** Draws [view], and nothing it isn't given; what the person does on it goes to [on]. */
@Composable
fun LauncherScreen(view: View, icons: (App) -> Drawable?, widgets: (PlacedWidget) -> AndroidView?, on: (Event) -> Unit) {
    val palette = palette(view.choices.theme, isSystemInDarkTheme(), LocalContext.current)
    StatusBar(dark = isDark(palette))
    MaterialTheme(scheme(palette)) {
        CompositionLocalProvider(LocalPalette provides palette, LocalAppIcons provides icons, LocalWidgets provides widgets) {
            Box(Modifier.fillMaxSize().background(palette.ground).safeDrawingPadding().imePadding()) { PageOnScreen(view, on) }
            view.menu?.let { MenuSheet(it, on) }
        }
    }
}

@Composable
private fun PageOnScreen(view: View, on: (Event) -> Unit) = when (view.page) {
    Page.SETUP -> SetupPage(view, on)
    Page.HOME -> HomePage(view, on)
    Page.DRAWER -> DrawerPage(view, on)
    Page.SETTINGS -> SettingsList(view, on)
    Page.SERVER -> ServerPage(view, on)
    Page.TALKING -> TalkingPage(view, on)
    Page.ACCESS -> AccessPage(view, on)
    Page.THEME -> ThemePage(view, on)
    Page.DRAWER_STYLE -> DrawerStylePage(view, on)
    Page.WISHES -> WishesPage(view, on)
    Page.WAKE -> WakePage(view, on)
    Page.WIDGETS -> WidgetsPage(view, on)
    Page.ADD_WIDGET -> AddWidgetPage(view, on)
    Page.CONNECTIONS -> ConnectionsPage(view, on)
    Page.OFFLINE -> OfflinePage(view, on)
    Page.CHATS -> ChatsPage(view, on)
    Page.CALENDARS -> CalendarsPage(view, on)
    Page.HOME_APP -> HomeAppPage(view, on)
}

/** Android's own icons at the top stay readable on every theme. */
@Composable
private fun StatusBar(dark: Boolean) {
    val root = LocalView.current
    SideEffect {
        val window = (root.context as? Activity)?.window ?: return@SideEffect
        WindowCompat.getInsetsController(window, root).run { isAppearanceLightStatusBars = !dark; isAppearanceLightNavigationBars = !dark }
    }
}

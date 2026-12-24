package launcher.widgets

import android.app.Activity
import android.appwidget.AppWidgetHost
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProviderInfo
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.os.Build
import android.view.View
import launcher.contracts.App
import launcher.contracts.PlacedWidget
import launcher.contracts.WidgetOffer

/** Shows widgets of other apps. Android draws what their apps send; the launcher reads nothing in them. */
class Widgets(private val context: Context) {
    private val manager = AppWidgetManager.getInstance(context)
    private val host = Host(context)

    /** Every widget for a home screen that an app on the phone offers, by the app's name. */
    fun offers(): List<WidgetOffer> = manager.installedProviders.filter { it.widgetCategory and AppWidgetProviderInfo.WIDGET_CATEGORY_HOME_SCREEN != 0 }.map(::offer).sortedBy { it.app.label.lowercase() }

    private fun offer(info: AppWidgetProviderInfo): WidgetOffer {
        val packages = context.packageManager
        val app = info.provider.packageName
        return WidgetOffer(info.provider.flattenToString(), info.loadLabel(packages), App(app, packages.getApplicationLabel(packages.getApplicationInfo(app, 0)).toString()))
    }

    /** A number for a widget that is still to come. [remove] gives it back. */
    fun newId(): Int = host.allocateAppWidgetId()

    /** Ties [offer] to [id]; false when the person has to allow it first, with [question]. */
    fun tie(id: Int, offer: WidgetOffer): Boolean = manager.bindAppWidgetIdIfAllowed(id, component(offer))

    /** Android's own question whether this launcher may show widgets. A yes ties [offer] to [id]. */
    fun question(id: Int, offer: WidgetOffer): Intent = Intent(AppWidgetManager.ACTION_APPWIDGET_BIND).putExtra(AppWidgetManager.EXTRA_APPWIDGET_ID, id).putExtra(AppWidgetManager.EXTRA_APPWIDGET_PROVIDER, component(offer))

    /** Whether the widget's app must ask the person something before the widget works. */
    fun needsSetup(id: Int): Boolean {
        val info = manager.getAppWidgetInfo(id) ?: return false
        val optional = Build.VERSION.SDK_INT >= 31 && info.widgetFeatures and AppWidgetProviderInfo.WIDGET_FEATURE_CONFIGURATION_OPTIONAL != 0
        return info.configure != null && !optional
    }

    /** Opens the page where the widget's app asks. The answer comes to [screen] under [code]. */
    fun setUp(id: Int, screen: Activity, code: Int) = host.startAppWidgetConfigureActivityForResult(screen, id, 0, code, null)

    /** The widget [id] as it is placed at first: at the height its app wishes. */
    fun placed(id: Int, offer: WidgetOffer): PlacedWidget {
        val pixels = manager.getAppWidgetInfo(id)?.minHeight ?: 0
        return PlacedWidget(id, "${offer.app.label}: ${offer.name}", (pixels / context.resources.displayMetrics.density).toInt().coerceIn(LOWEST, HIGHEST))
    }

    /** What to put on the screen for [id]; null when its app is gone. A long press on it calls [onLongPress]. */
    fun view(id: Int, onLongPress: () -> Unit): View? = manager.getAppWidgetInfo(id)?.let { info -> host.createView(context, id, info).also { (it as WidgetView).longPressed = onLongPress } }

    fun remove(id: Int) = host.deleteAppWidgetId(id)

    /** Widgets change while the screen is open, and rest otherwise. */
    fun wake() = host.startListening()
    fun rest() = host.stopListening()

    private fun component(offer: WidgetOffer) = ComponentName.unflattenFromString(offer.provider)

    private class Host(context: Context) : AppWidgetHost(context, NUMBER) {
        override fun onCreateView(context: Context, id: Int, info: AppWidgetProviderInfo?) = WidgetView(context)
    }

    private companion object {
        const val NUMBER = 1
        const val LOWEST = 60
        const val HIGHEST = 300
    }
}

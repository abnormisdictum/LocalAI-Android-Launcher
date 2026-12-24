package launcher.deeplink

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.content.pm.LauncherApps
import android.net.Uri
import android.os.Process
import android.provider.Settings
import launcher.contracts.App
import launcher.contracts.Link
import launcher.contracts.Problem
import launcher.contracts.Shortcut

/** Opens one link or app. It says when nothing opened, but can't know what the person then does there. */
class DeepLinks(private val context: Context) {
    private val phone = context.getSystemService(LauncherApps::class.java)
    private val me = Process.myUserHandle()

    fun open(app: App) = opening(app.label) {
        val main = phone.getActivityList(app.id, me).firstOrNull() ?: throw Problem("${app.label} is no longer on this phone.")
        phone.startMainActivity(main.componentName, me, null, null)
    }

    fun open(shortcut: Shortcut) = opening(shortcut.app.label) { phone.startShortcut(shortcut.app.id, shortcut.id, null, null, me) }

    fun open(link: Link) = opening("An app for that") { context.startActivity(intent(link)) }

    /** Android's page about [app], where it can be removed. */
    fun about(app: App) = opening(app.label) { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.fromParts("package", app.id, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK)) }

    private fun opening(name: String, open: () -> Unit) = try {
        open()
    } catch (missing: ActivityNotFoundException) {
        throw Problem("$name isn't on this phone.", cause = missing)
    } catch (refused: SecurityException) {
        throw Problem("$name can't be opened from here.", cause = refused)
    } catch (refused: IllegalStateException) {
        throw Problem("$name can't be opened from here.", cause = refused)
    }

    private fun intent(link: Link): Intent = Intent(link.action).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK).apply {
        if (link.address.isNotEmpty()) data = Uri.parse(link.address)
        if (link.app.isNotEmpty()) setPackage(link.app)
        link.extras.forEach { (name, value) -> putValue(name, value) }
    }

    private fun Intent.putValue(name: String, value: Any) = when (value) {
        is Int -> putExtra(name, value)
        is Boolean -> putExtra(name, value)
        else -> putExtra(name, value.toString())
    }
}

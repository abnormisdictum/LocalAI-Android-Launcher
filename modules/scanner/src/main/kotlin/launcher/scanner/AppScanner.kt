package launcher.scanner

import android.content.Context
import android.content.Intent
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.content.pm.LauncherApps.ShortcutQuery
import android.graphics.drawable.Drawable
import android.net.Uri
import android.os.Handler
import android.os.Looper
import android.os.Process
import android.os.UserHandle
import android.provider.MediaStore
import launcher.contracts.App
import launcher.contracts.Shortcut

/** Lists the apps on the phone and what each offers. */
class AppScanner(private val context: Context) {
    private val phone = context.getSystemService(LauncherApps::class.java)
    private val me = Process.myUserHandle()
    private var watcher: LauncherApps.Callback? = null

    /** Every app with an icon, but this one, by name. */
    fun apps(): List<App> = phone.getActivityList(null, me).filter { it.applicationInfo.packageName != context.packageName }
        .distinctBy { it.applicationInfo.packageName }.map(::app).sortedBy { it.label.lowercase() }

    private fun app(info: LauncherActivityInfo) = App(info.applicationInfo.packageName, info.label.toString())

    fun icon(app: App): Drawable? = phone.getActivityList(app.id, me).firstOrNull()?.getBadgedIcon(0)

    /** What [app] offers on a long press. Android tells this only to the phone's home app or assistant. */
    fun shortcuts(app: App): List<Shortcut> {
        if (!phone.hasShortcutHostPermission()) return emptyList()
        val query = ShortcutQuery().setPackage(app.id).setQueryFlags(ShortcutQuery.FLAG_MATCH_MANIFEST or ShortcutQuery.FLAG_MATCH_DYNAMIC)
        return phone.getShortcuts(query, me).orEmpty().filter { it.isEnabled }.map { Shortcut(app, it.id, (it.shortLabel ?: it.id).toString()) }
    }

    /** The apps to start with next to the voice line: phone, messages, maps and camera, as far as the phone has them. */
    fun usual(): List<String> = USUAL.mapNotNull { intent -> context.packageManager.resolveActivity(intent, 0)?.activityInfo?.packageName }
        .filter { phone.getActivityList(it, me).isNotEmpty() }.distinct()

    /** Calls [changed] whenever an app is installed, updated or removed. */
    fun watch(changed: () -> Unit) {
        stopWatching()
        watcher = Watcher(changed).also { phone.registerCallback(it, Handler(Looper.getMainLooper())) }
    }

    fun stopWatching() {
        watcher?.let(phone::unregisterCallback)
        watcher = null
    }

    private class Watcher(private val changed: () -> Unit) : LauncherApps.Callback() {
        override fun onPackageAdded(packageName: String, user: UserHandle) = changed()
        override fun onPackageChanged(packageName: String, user: UserHandle) = changed()
        override fun onPackageRemoved(packageName: String, user: UserHandle) = changed()
        override fun onPackagesAvailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = changed()
        override fun onPackagesUnavailable(packageNames: Array<String>, user: UserHandle, replacing: Boolean) = changed()
    }

    private companion object {
        val USUAL = listOf(
            Intent(Intent.ACTION_DIAL),
            Intent(Intent.ACTION_SENDTO, Uri.parse("smsto:")),
            Intent(Intent.ACTION_VIEW, Uri.parse("geo:0,0")),
            Intent(MediaStore.INTENT_ACTION_STILL_IMAGE_CAMERA),
        )
    }
}

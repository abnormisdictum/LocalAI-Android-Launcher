package launcher.app

import android.content.ComponentName
import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.pm.ActivityInfo
import android.content.pm.ApplicationInfo
import android.content.pm.LauncherActivityInfo
import android.content.pm.LauncherApps
import android.database.MatrixCursor
import android.graphics.Rect
import android.net.Uri
import android.os.Bundle
import android.os.Process
import android.os.UserHandle
import android.provider.ContactsContract.CommonDataKinds.Phone as Rows
import java.util.concurrent.CopyOnWriteArrayList
import org.robolectric.annotation.Implementation
import org.robolectric.annotation.Implements
import org.robolectric.shadow.api.Shadow
import org.robolectric.shadows.ShadowContentResolver
import org.robolectric.shadows.ShadowLauncherApps

/** Robolectric's list of apps, which also notes which one was opened. */
@Implements(LauncherApps::class)
class OpeningApps : ShadowLauncherApps() {
    @Implementation protected fun startMainActivity(which: ComponentName, user: UserHandle, bounds: Rect?, options: Bundle?) {
        opened += which.packageName
    }

    companion object {
        val opened = mutableListOf<String>()
    }
}

/** Puts [apps], an id and a name each, on the simulated phone. */
fun install(app: LauncherApp, vararg apps: Pair<String, String>) {
    val shadow = Shadow.extract<ShadowLauncherApps>(app.getSystemService(LauncherApps::class.java))
    apps.forEach { (id, name) -> shadow.addActivity(Process.myUserHandle(), iconOf(app, id, name)) }
}

private fun iconOf(app: LauncherApp, id: String, name: String): LauncherActivityInfo {
    val about = ActivityInfo().apply { packageName = id; this.name = "$id.Main"; nonLocalizedLabel = name; applicationInfo = ApplicationInfo().apply { packageName = id } }
    val internal = Class.forName("android.content.pm.LauncherActivityInfoInternal")
    val states = Class.forName("android.content.pm.IncrementalStatesInfo")
    val inner = internal.getConstructor(ActivityInfo::class.java, states, UserHandle::class.java).newInstance(about, states.getConstructor(Boolean::class.java, Float::class.java, Long::class.java).newInstance(false, 1f, 0L), Process.myUserHandle())
    return LauncherActivityInfo::class.java.getDeclaredConstructor(android.content.Context::class.java, internal).apply { isAccessible = true }.newInstance(app, inner)
}

/** Contacts with one mobile number each. */
class FakeContacts(private vararg val people: Pair<String, String>) : ContentProvider() {
    override fun query(uri: Uri, columns: Array<String>?, where: String?, values: Array<String>?, order: String?) = MatrixCursor(columns!!).apply {
        people.forEach { (name, number) -> addRow(columns.map { when (it) { Rows.DISPLAY_NAME -> name; Rows.NUMBER, Rows.NORMALIZED_NUMBER -> number; Rows.TYPE -> Rows.TYPE_MOBILE; else -> null } }) }
    }

    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun insert(uri: Uri, values: ContentValues?): Uri? = null
    override fun delete(uri: Uri, where: String?, values: Array<String>?) = 0
    override fun update(uri: Uri, change: ContentValues?, where: String?, values: Array<String>?) = 0
}

fun know(vararg people: Pair<String, String>) = ShadowContentResolver.registerProviderInternal("com.android.contacts", FakeContacts(*people).apply { onCreate() })

/** Three calendars, and the appointments that are put into it. */
class FakeCalendar : ContentProvider() {
    val kept = CopyOnWriteArrayList<ContentValues>()

    /** Which rows it was asked for. */
    val asked = CopyOnWriteArrayList<String>()

    /** Google's, and what DAVx5 leaves: one is marked as hidden, and one can only be read. */
    var calendars = listOf(
        mapOf("_id" to 1L, "calendar_displayName" to "me@gmail.com", "account_name" to "me@gmail.com", "account_type" to "com.google", "sync_events" to 1, "calendar_access_level" to 700),
        mapOf("_id" to 4L, "calendar_displayName" to "Holidays", "account_name" to "me@home", "account_type" to "bitfire.at.davdroid", "sync_events" to 1, "calendar_access_level" to 200),
        mapOf("_id" to 5L, "calendar_displayName" to "Personal", "account_name" to "me@home", "account_type" to "bitfire.at.davdroid", "sync_events" to 1, "calendar_access_level" to 700, "visible" to 0),
    )

    override fun query(uri: Uri, columns: Array<String>?, where: String?, values: Array<String>?, order: String?) = MatrixCursor(columns!!).apply {
        asked += where.orEmpty()
        if ("instances" in uri.path!!) kept.forEach { one -> addRow(columns.map { one.get(when (it) { "begin" -> "dtstart"; "end" -> "dtend"; else -> it }) }) }
        else calendars.forEach { one -> addRow(columns.map(one::get)) }
    }

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        if ("events" in uri.path!!) kept += values!!
        return ContentUris.withAppendedId(uri, 9)
    }

    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null
    override fun delete(uri: Uri, where: String?, values: Array<String>?) = 0
    override fun update(uri: Uri, change: ContentValues?, where: String?, values: Array<String>?) = 0
}

fun keepCalendar() = FakeCalendar().also { ShadowContentResolver.registerProviderInternal("com.android.calendar", it) }

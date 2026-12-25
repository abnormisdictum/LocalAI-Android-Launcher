package launcher.app

import android.Manifest
import android.app.Activity
import android.app.KeyguardManager
import android.app.NotificationManager
import android.app.role.RoleManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.content.pm.PackageManager.PERMISSION_GRANTED
import android.net.ConnectivityManager
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.result.contract.ActivityResultContract
import androidx.activity.result.contract.ActivityResultContracts.OpenDocument
import androidx.activity.result.contract.ActivityResultContracts.RequestMultiplePermissions
import androidx.activity.result.contract.ActivityResultContracts.StartActivityForResult
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.suspendCancellableCoroutine
import kotlinx.coroutines.withContext
import launcher.contracts.Access
import launcher.contracts.Problem

/** The phone as the open [screen] sees it. */
class AndroidPhone(private val context: Context) : Phone {
    @Volatile var screen: MainActivity? = null
    private var answer: CompletableDeferred<Boolean>? = null

    /** What this edition asks Android for: some are built with less. */
    override val offered: Set<Access> by lazy {
        val declared = context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_PERMISSIONS).requestedPermissions.orEmpty()
        Access.entries.filter { declared.toList().containsAll(permissions(it)) && (it != Access.NOTIFICATIONS || listener != null) }.toSet()
    }

    /** The part of the launcher that Android shows notifications to, if this edition has it. */
    private val listener: ComponentName? by lazy {
        context.packageManager.getPackageInfo(context.packageName, PackageManager.GET_SERVICES).services.orEmpty()
            .find { it.permission == Manifest.permission.BIND_NOTIFICATION_LISTENER_SERVICE }?.let { ComponentName(it.packageName, it.name) }
    }

    private val roles get() = context.getSystemService(RoleManager::class.java)

    override val granted: Set<Access> get() = Access.entries.filter(::has).toSet()
    override val isLocked: Boolean get() = context.getSystemService(KeyguardManager::class.java).isKeyguardLocked
    override val isHome: Boolean get() = roles.isRoleHeld(RoleManager.ROLE_HOME)

    override suspend fun allow(access: Access): Boolean {
        if (has(access)) return true
        if (access !in offered) throw Problem("This edition of the launcher was built without that, so that Play Protect lets you install it.")
        when (access) {
            Access.BRIGHTNESS -> ask(StartActivityForResult(), Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", context.packageName, null)))
            Access.NOTIFICATIONS -> ask(StartActivityForResult(), notificationPage())
            Access.BUBBLE -> ask(StartActivityForResult(), Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.fromParts("package", context.packageName, null)))
            else -> ask(RequestMultiplePermissions(), permissions(access).toTypedArray())
        }
        return has(access)
    }

    override suspend fun becomeHome() {
        if (roles.isRoleAvailable(RoleManager.ROLE_HOME) && !isHome) ask(StartActivityForResult(), roles.createRequestRoleIntent(RoleManager.ROLE_HOME))
    }

    override fun show() = context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    override suspend fun agrees(question: Intent): Boolean = ask(StartActivityForResult(), question)?.resultCode == Activity.RESULT_OK

    override suspend fun answers(open: (Activity, Int) -> Unit): Boolean = withContext(Dispatchers.Main) {
        val on = screen ?: return@withContext false
        CompletableDeferred<Boolean>().also { answer = it; open(on, ANSWER) }.await()
    }

    /** What came of another app's page, as the screen was told. */
    fun answered(code: Int, result: Int) { if (code == ANSWER) answer?.complete(result == Activity.RESULT_OK) }

    override val metered: Boolean get() = context.getSystemService(ConnectivityManager::class.java).isActiveNetworkMetered

    override suspend fun pickFile(): Picked? = ask(OpenDocument(), arrayOf("*/*"))?.let { file -> Picked(nameOf(file)) { context.contentResolver.openInputStream(file) ?: throw Problem("That file can't be opened.") } }

    private fun nameOf(file: Uri) = context.contentResolver.query(file, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null } ?: "Model"

    private fun has(access: Access) = when (access) {
        Access.BRIGHTNESS -> Settings.System.canWrite(context)
        Access.BUBBLE -> Settings.canDrawOverlays(context)
        Access.NOTIFICATIONS -> listener?.let(context.getSystemService(NotificationManager::class.java)::isNotificationListenerAccessGranted) == true
        else -> permissions(access).all { context.checkSelfPermission(it) == PERMISSION_GRANTED }
    }

    /** Android's own switch for reading notifications: before Android 11, in a list of all apps that can. */
    private fun notificationPage() = if (Build.VERSION.SDK_INT < 30) Intent(Settings.ACTION_NOTIFICATION_LISTENER_SETTINGS)
    else Intent(Settings.ACTION_NOTIFICATION_LISTENER_DETAIL_SETTINGS).putExtra(Settings.EXTRA_NOTIFICATION_LISTENER_COMPONENT_NAME, listener?.flattenToString())

    private fun permissions(access: Access): List<String> = when (access) {
        Access.MICROPHONE -> listOf(Manifest.permission.RECORD_AUDIO)
        Access.NOTIFY -> if (Build.VERSION.SDK_INT >= 33) listOf(Manifest.permission.POST_NOTIFICATIONS) else emptyList()
        Access.CONTACTS -> listOf(Manifest.permission.READ_CONTACTS)
        Access.CALENDAR -> listOf(Manifest.permission.READ_CALENDAR, Manifest.permission.WRITE_CALENDAR)
        Access.PHONE -> listOf(Manifest.permission.CALL_PHONE)
        Access.MISSED_CALLS -> listOf(Manifest.permission.READ_CALL_LOG)
        Access.SEND_TEXTS -> listOf(Manifest.permission.SEND_SMS)
        Access.READ_TEXTS -> listOf(Manifest.permission.READ_SMS)
        Access.HOME_NETWORK -> if (Build.VERSION.SDK_INT >= 37) listOf(Manifest.permission.ACCESS_LOCAL_NETWORK) else emptyList()
        Access.BRIGHTNESS, Access.NOTIFICATIONS, Access.BUBBLE -> emptyList()
    }

    /** Opens one of Android's own questions and waits until it is closed. Without a screen there is nobody to ask. */
    private suspend fun <I, O> ask(contract: ActivityResultContract<I, O>, input: I): O? = withContext(Dispatchers.Main) {
        val registry = screen?.activityResultRegistry ?: return@withContext null
        suspendCancellableCoroutine<O?> { waiting ->
            var close = {}
            val question = registry.register(UUID.randomUUID().toString(), contract) { answer -> close(); waiting.resume(answer) { _, _, _ -> } }
            close = question::unregister
            waiting.invokeOnCancellation { question.unregister() }
            question.launch(input)
        }
    }

    private companion object {
        const val ANSWER = 1
    }
}

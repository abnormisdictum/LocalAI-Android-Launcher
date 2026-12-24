package launcher.notifications

import android.app.Notification
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Bundle
import android.service.notification.NotificationListenerService
import android.service.notification.StatusBarNotification
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.withTimeoutOrNull
import launcher.contracts.Alert
import launcher.contracts.Problem

/** Reads, answers and clears the notifications that wait on the phone, only when asked to. */
class Notifications(private val context: Context) {

    /** What waits, the newest first. */
    suspend fun waiting(): List<Alert> = listener().activeNotifications.orEmpty().filter(::isMessage).map(::alert).filter { it.text.isNotEmpty() }.sortedByDescending { it.at }

    /** Hands [text] to the app that showed [alert], through its own reply box. */
    suspend fun reply(alert: Alert, text: String) {
        val shown = listener().activeNotifications.orEmpty().find { it.key == alert.key && alert(it).from == alert.from }
        val action = shown?.let(::replyBox) ?: throw Problem("The message from ${alert.from} is gone, so there is nothing to reply to.")
        val filled = Intent().also { RemoteInput.addResultsToIntent(action.remoteInputs, it, Bundle().apply { action.remoteInputs.filter(RemoteInput::getAllowFreeFormInput).forEach { box -> putCharSequence(box.resultKey, text) } }) }
        try {
            action.actionIntent.send(context, 0, filled)
        } catch (gone: PendingIntent.CanceledException) {
            throw Problem("${alert.app} didn't take the reply.", cause = gone)
        }
    }

    /** Takes [alerts] away, as a swipe does. */
    suspend fun clear(alerts: List<Alert>) = listener().let { open -> alerts.forEach { open.cancelNotification(it.key) } }

    /** Android opens the door shortly after the person allows it, or after the launcher was restarted. */
    private suspend fun listener(): Listener {
        if (Listener.open.value == null) NotificationListenerService.requestRebind(ComponentName(context, Listener::class.java))
        return withTimeoutOrNull(MOST_WAIT_MS) { Listener.open.filterNotNull().first() } ?: throw Problem("Android hasn't let the launcher see your notifications yet. Try again in a moment.")
    }

    /** Leaves out the launcher's own, what an app keeps showing (such as music), and headings of groups. */
    private fun isMessage(shown: StatusBarNotification) = shown.packageName != context.packageName && shown.isClearable && shown.notification.flags and Notification.FLAG_GROUP_SUMMARY == 0

    private fun alert(shown: StatusBarNotification) = Alert(
        from = shown.notification.extras.getCharSequence(Notification.EXTRA_TITLE)?.toString().orEmpty(),
        key = shown.key, app = labelOf(shown.packageName), text = words(shown.notification.extras).take(MOST_LETTERS), at = shown.postTime, canReply = replyBox(shown) != null,
    )

    private fun words(extras: Bundle): String = (extras.getCharSequence(Notification.EXTRA_BIG_TEXT) ?: extras.getCharSequence(Notification.EXTRA_TEXT))?.toString().orEmpty().trim()

    private fun replyBox(shown: StatusBarNotification): Notification.Action? = shown.notification.actions?.find { action -> action.remoteInputs?.any(RemoteInput::getAllowFreeFormInput) == true }

    private fun labelOf(app: String): String = try {
        context.packageManager.run { getApplicationLabel(getApplicationInfo(app, 0)).toString() }
    } catch (_: PackageManager.NameNotFoundException) {
        app
    }

    private companion object {
        const val MOST_LETTERS = 500
        const val MOST_WAIT_MS = 5_000L
    }
}

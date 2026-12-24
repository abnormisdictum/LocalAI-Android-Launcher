package launcher.app

import android.app.Application
import android.app.Notification
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.RemoteInput
import android.content.ComponentName
import android.content.Intent
import android.graphics.drawable.Icon
import launcher.notifications.Listener
import org.robolectric.Robolectric
import org.robolectric.Shadows.shadowOf

/** Notifications of other apps, and the replies given to them. */
class FakeNotifications(private val app: Application) {
    private val listener = Robolectric.buildService(Listener::class.java).create().get()
    private var count = 0

    /** What was typed into reply boxes, as the other app gets it. */
    val replies get() = shadowOf(app).broadcastIntents.filter { it.action == REPLY }.map { RemoteInput.getResultsFromIntent(it)?.getCharSequence(BOX)?.toString() }
    val left get() = listener.activeNotifications.size

    init {
        shadowOf(app.getSystemService(NotificationManager::class.java)).setNotificationListenerAccessGranted(ComponentName(app, Listener::class.java), true)
        listener.onListenerConnected()
    }

    fun arrives(from: String, text: String, canReply: Boolean = false, ongoing: Boolean = false) {
        val made = Notification.Builder(app, "messages").setSmallIcon(android.R.drawable.ic_dialog_email).setContentTitle(from).setContentText(text).setOngoing(ongoing)
        if (canReply) made.addAction(Notification.Action.Builder(null as Icon?, "Reply", answer()).addRemoteInput(RemoteInput.Builder(BOX).build()).build())
        shadowOf(listener).addActiveNotification("com.other.chat", ++count, made.build())
    }

    private fun answer() = PendingIntent.getBroadcast(app, 1, Intent(REPLY), PendingIntent.FLAG_MUTABLE)

    private companion object {
        const val REPLY = "com.other.chat.REPLY"
        const val BOX = "words"
    }
}

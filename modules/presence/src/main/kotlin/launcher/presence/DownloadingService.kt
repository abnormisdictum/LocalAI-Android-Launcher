package launcher.presence

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.IBinder
import android.os.PowerManager

/** Does nothing but tell Android, and the person, that something is being downloaded, so that both let it go on. */
class DownloadingService : Service() {
    /** Keeps the phone from falling asleep in the middle of a file. */
    private val awake by lazy { getSystemService(PowerManager::class.java).newWakeLock(PowerManager.PARTIAL_WAKE_LOCK, "launcher:download").apply { setReferenceCounted(false) } }

    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        // Android wants the notification even when the download has ended in the meantime.
        startForeground(NUMBER, notification(this, intent?.getStringExtra(NAME).orEmpty(), 0), ServiceInfo.FOREGROUND_SERVICE_TYPE_DATA_SYNC)
        running = this
        if (wanted) awake.acquire(MOST_MS) else stopSelf()
        return START_NOT_STICKY
    }

    /** Android allows six hours a day in the background; opening the launcher starts them anew. */
    override fun onTimeout(startId: Int, type: Int) = stopSelf()

    override fun onDestroy() {
        running = null
        if (awake.isHeld) awake.release()
        super.onDestroy()
    }

    internal companion object {
        const val NUMBER = 2
        const val NAME = "name"
        private const val CHANNEL = "downloads"
        private const val MOST_MS = 6 * 60 * 60_000L

        @Volatile var running: DownloadingService? = null

        /** Whether anything is still to be downloaded. */
        @Volatile var wanted = false

        fun notification(context: Context, name: String, percent: Int): Notification {
            context.getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, context.getString(R.string.downloading_channel), NotificationManager.IMPORTANCE_LOW))
            val open = context.packageManager.getLaunchIntentForPackage(context.packageName)?.let { PendingIntent.getActivity(context, 0, it, PendingIntent.FLAG_IMMUTABLE) }
            return Notification.Builder(context, CHANNEL).setSmallIcon(R.drawable.downloading).setContentTitle(context.getString(R.string.downloading_title, name))
                .setProgress(100, percent, percent == 0).setContentIntent(open).setOngoing(true).setOnlyAlertOnce(true).build()
        }
    }
}

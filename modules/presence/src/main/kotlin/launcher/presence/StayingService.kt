package launcher.presence

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Build
import android.os.IBinder

/** Does nothing but tell Android, and the person, that the launcher still listens or talks. */
class StayingService : Service() {
    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        val told = notification(waits = intent?.getBooleanExtra(WAITS, false) == true)
        if (Build.VERSION.SDK_INT >= 30) startForeground(NUMBER, told, ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(NUMBER, told)
        // Android wouldn't let it hear anything when started again from the background.
        return START_NOT_STICKY
    }

    private fun notification(waits: Boolean): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.staying_channel), NotificationManager.IMPORTANCE_LOW))
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.staying).setContentTitle(getString(if (waits) R.string.staying_title else R.string.talking_title)).setContentText(getString(if (waits) R.string.staying_text else R.string.talking_text)).setContentIntent(open).setOngoing(true).build()
    }

    companion object {
        const val WAITS = "waits"
        private const val NUMBER = 1
        private const val CHANNEL = "wake"
    }
}

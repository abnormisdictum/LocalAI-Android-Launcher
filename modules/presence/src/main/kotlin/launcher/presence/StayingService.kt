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

/** Does nothing but tell Android, and the person, that the launcher is still listening. */
class StayingService : Service() {
    override fun onBind(intent: Intent): IBinder? = null

    override fun onStartCommand(intent: Intent?, flags: Int, id: Int): Int {
        if (Build.VERSION.SDK_INT >= 30) startForeground(NUMBER, notification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_MICROPHONE) else startForeground(NUMBER, notification())
        // Android wouldn't let it hear anything when started again from the background.
        return START_NOT_STICKY
    }

    private fun notification(): Notification {
        getSystemService(NotificationManager::class.java).createNotificationChannel(NotificationChannel(CHANNEL, getString(R.string.staying_channel), NotificationManager.IMPORTANCE_LOW))
        val open = packageManager.getLaunchIntentForPackage(packageName)?.let { PendingIntent.getActivity(this, 0, it, PendingIntent.FLAG_IMMUTABLE) }
        return Notification.Builder(this, CHANNEL).setSmallIcon(R.drawable.staying).setContentTitle(getString(R.string.staying_title)).setContentText(getString(R.string.staying_text)).setContentIntent(open).setOngoing(true).build()
    }

    private companion object {
        const val NUMBER = 1
        const val CHANNEL = "wake"
    }
}

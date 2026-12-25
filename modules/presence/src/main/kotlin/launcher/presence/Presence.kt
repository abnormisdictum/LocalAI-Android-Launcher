package launcher.presence

import android.app.KeyguardManager
import android.app.NotificationManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

/** Keeps the launcher running while other apps are open, and knows whether the phone is in use. */
class Presence(private val context: Context) {
    private val service = Intent(context, StayingService::class.java)

    /** Keeps running from now on, with the microphone and the voice: to wait for the wake word if it [waits], or else for a conversation. Android allows this only while the launcher is on the screen, and shows a notification for it. */
    fun stay(waits: Boolean) { context.startForegroundService(service.putExtra(StayingService.WAITS, waits)) }

    fun leave() { context.stopService(service) }

    /** Keeps running while [name] is downloaded, and shows how far it is. Android lets this begin only while the launcher is on the screen; otherwise it waits for the next call. */
    fun download(name: String, percent: Int) {
        DownloadingService.wanted = true
        if (DownloadingService.running != null) return context.getSystemService(NotificationManager::class.java).notify(DownloadingService.NUMBER, DownloadingService.notification(context, name, percent))
        try {
            context.startForegroundService(Intent(context, DownloadingService::class.java).putExtra(DownloadingService.NAME, name))
        } catch (_: IllegalStateException) {
            // The launcher isn't on the screen.
        }
    }

    /** Nothing is left to download. A service that is only just starting sees that for itself: Android doesn't allow stopping it before. */
    fun downloaded() {
        DownloadingService.wanted = false
        DownloadingService.running?.stopSelf()
    }

    /** Calls [changed] whenever the phone is unlocked (true) or its screen goes off (false). */
    fun watch(changed: (Boolean) -> Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = changed(intent.action != Intent.ACTION_SCREEN_OFF && !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked)
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) })
    }
}

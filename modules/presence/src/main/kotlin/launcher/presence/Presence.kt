package launcher.presence

import android.app.KeyguardManager
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter

/** Keeps the launcher running while other apps are open, and knows whether the phone is in use. */
class Presence(private val context: Context) {
    private val service = Intent(context, StayingService::class.java)

    /** Keeps running from now on. Android allows this only while the launcher is on the screen, and shows a notification for it. */
    fun stay() { context.startForegroundService(service) }

    fun leave() { context.stopService(service) }

    /** Calls [changed] whenever the phone is unlocked (true) or its screen goes off (false). */
    fun watch(changed: (Boolean) -> Unit) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(context: Context, intent: Intent) = changed(intent.action != Intent.ACTION_SCREEN_OFF && !context.getSystemService(KeyguardManager::class.java).isKeyguardLocked)
        }
        context.registerReceiver(receiver, IntentFilter(Intent.ACTION_SCREEN_OFF).apply { addAction(Intent.ACTION_SCREEN_ON); addAction(Intent.ACTION_USER_PRESENT) })
    }
}

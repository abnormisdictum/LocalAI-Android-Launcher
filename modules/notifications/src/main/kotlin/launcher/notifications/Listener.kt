package launcher.notifications

import android.service.notification.NotificationListenerService
import kotlinx.coroutines.flow.MutableStateFlow

/** Android's door to the notifications. It is open only while the person allows it, and nothing is kept here. */
class Listener : NotificationListenerService() {
    override fun onListenerConnected() { open.value = this }

    override fun onListenerDisconnected() { open.value = null }

    override fun onDestroy() {
        open.value = null
        super.onDestroy()
    }

    internal companion object {
        val open = MutableStateFlow<Listener?>(null)
    }
}

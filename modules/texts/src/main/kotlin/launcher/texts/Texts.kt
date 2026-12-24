package launcher.texts

import android.app.Activity
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.provider.Telephony.Sms
import android.telephony.SmsManager
import java.util.UUID
import kotlinx.coroutines.CompletableDeferred
import kotlinx.coroutines.withTimeoutOrNull
import launcher.contracts.Arrived
import launcher.contracts.Person
import launcher.contracts.Problem

/** Reads and sends text messages (SMS). */
class Texts(private val context: Context) {

    /** Sends [text] to [person], and returns once the phone network has taken it. */
    suspend fun send(person: Person, text: String) {
        val sent = CompletableDeferred<Boolean>()
        // A name of its own for each message, so that no other message's result is taken for this one's.
        val action = "${context.packageName}.SENT.${UUID.randomUUID()}"
        val manager = manager()
        val parts = manager.divideMessage(text)
        val receiver = Results(parts.size, sent)
        listen(receiver, action)
        try {
            val result = PendingIntent.getBroadcast(context, 0, Intent(action).setPackage(context.packageName), PendingIntent.FLAG_IMMUTABLE)
            allowed("send texts") { manager.sendMultipartTextMessage(person.number, null, parts, ArrayList(parts.map { result }), null) }
            val taken = withTimeoutOrNull(MOST_WAIT_MS) { sent.await() } ?: throw Problem("The phone network hasn't confirmed the message. Check your messages app before you send it again.")
            if (!taken) throw Problem("The message to ${person.name} was not sent. Check your signal.")
        } finally {
            context.unregisterReceiver(receiver)
        }
    }

    /** The latest texts that arrived since [since] (milliseconds), the newest first. [Arrived.from] is a number, or a company's name. */
    fun latest(since: Long): List<Arrived> = allowed("read texts") {
        context.contentResolver.query(Sms.Inbox.CONTENT_URI, arrayOf(Sms.ADDRESS, Sms.BODY, Sms.DATE), "${Sms.DATE} > ?", arrayOf(since.toString()), "${Sms.DATE} DESC")?.use { row ->
            generateSequence { if (row.moveToNext()) Arrived(row.getString(0).orEmpty(), row.getString(1).orEmpty(), row.getLong(2)) else null }.take(MOST).toList()
        }.orEmpty()
    }

    @Suppress("DEPRECATION") // the replacement is only in Android 12 and newer
    private fun manager(): SmsManager = (if (Build.VERSION.SDK_INT >= 31) context.getSystemService(SmsManager::class.java) else SmsManager.getDefault()) ?: throw Problem("This device can't send texts.")

    private fun listen(receiver: BroadcastReceiver, action: String) {
        if (Build.VERSION.SDK_INT >= 33) context.registerReceiver(receiver, IntentFilter(action), Context.RECEIVER_NOT_EXPORTED)
        else @Suppress("UnspecifiedRegisterReceiverFlag") context.registerReceiver(receiver, IntentFilter(action))
    }

    private fun <T> allowed(what: String, block: () -> T): T = try {
        block()
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not $what yet. Allow it in Settings, Phone access.", cause = refused)
    }

    /** Waits for the result of each of the [left] parts of a message: it is sent when all of them are. */
    private class Results(private var left: Int, private val sent: CompletableDeferred<Boolean>) : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            left--
            if (resultCode != Activity.RESULT_OK) sent.complete(false) else if (left == 0) sent.complete(true)
        }
    }

    private companion object {
        const val MOST = 100
        const val MOST_WAIT_MS = 30_000L
    }
}

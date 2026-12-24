package launcher.calls

import android.content.ActivityNotFoundException
import android.content.Context
import android.content.Intent
import android.net.Uri
import android.os.Bundle
import android.content.ContentResolver
import android.provider.CallLog
import launcher.contracts.Arrived
import launcher.contracts.Person
import launcher.contracts.Problem

/** Places calls and lists the ones that were missed. */
class Calls(private val context: Context) {

    fun call(person: Person) = allowed("make calls") {
        try {
            context.startActivity(Intent(Intent.ACTION_CALL, Uri.fromParts("tel", person.number, null)).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        } catch (missing: ActivityNotFoundException) {
            throw Problem("This device can't make calls.", cause = missing)
        }
    }

    /** The missed calls since [since] (milliseconds), the latest first. */
    fun missed(since: Long): List<Arrived> = allowed("see missed calls") {
        val query = Bundle().apply {
            putString(ContentResolver.QUERY_ARG_SQL_SELECTION, "${CallLog.Calls.TYPE} = ${CallLog.Calls.MISSED_TYPE} AND ${CallLog.Calls.DATE} > ?")
            putStringArray(ContentResolver.QUERY_ARG_SQL_SELECTION_ARGS, arrayOf(since.toString()))
            putString(ContentResolver.QUERY_ARG_SQL_SORT_ORDER, "${CallLog.Calls.DATE} DESC")
        }
        context.contentResolver.query(CallLog.Calls.CONTENT_URI, arrayOf(CallLog.Calls.NUMBER, CallLog.Calls.CACHED_NAME, CallLog.Calls.DATE), query, null)?.use { row ->
            generateSequence { if (row.moveToNext()) Arrived(row.getString(1)?.ifBlank { null } ?: row.getString(0)?.ifBlank { null } ?: "Unknown", "Missed call", row.getLong(2)) else null }.take(MOST).toList()
        }.orEmpty()
    }

    private fun <T> allowed(what: String, block: () -> T): T = try {
        block()
    } catch (refused: SecurityException) {
        throw Problem("The launcher may not $what yet. Allow it in Settings, Phone access.", cause = refused)
    }

    private companion object {
        const val MOST = 20
    }
}

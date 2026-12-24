package launcher.contacts

import android.content.Context
import android.database.Cursor
import android.provider.ContactsContract.CommonDataKinds.Phone
import launcher.contracts.Person
import launcher.contracts.Problem

/** Finds people in the phone's contacts. */
class Contacts(private val context: Context) {

    /** Who [said] can mean, with one entry for each of their numbers. A number is taken as it is. */
    fun find(said: String): List<Person> {
        if (isNumber(said)) return listOf(Person(said, said.filter { it.isDigit() || it in "+*#" }))
        return matching(said, all()).distinctBy { it.number.filter(Char::isDigit).takeLast(COMPARED) }
    }

    /** The name that belongs to [number], or the number itself. */
    fun nameOf(number: String): String {
        val end = number.filter(Char::isDigit).takeLast(COMPARED)
        return if (end.length < COMPARED) number else all().find { it.number.filter(Char::isDigit).endsWith(end) }?.name ?: number
    }

    private fun isNumber(said: String) = said.count(Char::isDigit) >= 3 && said.none(Char::isLetter)

    private fun all(): List<Person> {
        val columns = arrayOf(Phone.DISPLAY_NAME, Phone.NUMBER, Phone.NORMALIZED_NUMBER, Phone.TYPE, Phone.LABEL)
        val rows = try {
            context.contentResolver.query(Phone.CONTENT_URI, columns, null, null, Phone.IS_SUPER_PRIMARY + " DESC")
        } catch (refused: SecurityException) {
            throw Problem("The launcher may not see your contacts yet. Allow it in Settings, Phone access.", cause = refused)
        }
        return rows?.use { generateSequence { if (it.moveToNext()) person(it) else null }.toList() }.orEmpty().filter { it.name.isNotBlank() && it.number.isNotBlank() }
    }

    private fun person(row: Cursor) = Person(
        name = row.getString(0).orEmpty(),
        number = row.getString(2) ?: row.getString(1).orEmpty(),
        kind = Phone.getTypeLabel(context.resources, row.getInt(3), row.getString(4)).toString(),
    )

    private companion object {
        /** The same number may be written with or without its country code, so only its end is compared. */
        const val COMPARED = 9
    }
}

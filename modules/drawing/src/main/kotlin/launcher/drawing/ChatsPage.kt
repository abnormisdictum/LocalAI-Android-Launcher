package launcher.drawing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import java.math.BigDecimal
import java.math.RoundingMode
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.View

/** How conversations are kept on the server. */
@Composable
internal fun ChatsPage(view: View, on: (Event) -> Unit) = PageOf("Chats on your server", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    var custom by rememberSaveable { mutableStateOf(choices.chatMinutes !in LENGTHS) }
    fun choose(minutes: Int) = on(Event.Choose(choices.copy(chatMinutes = minutes)))
    Words("What you say within this time goes into one chat in the Launcher project. After that, a new chat begins.")
    DropDown("One chat for", if (custom) CUSTOM else inWords(choices.chatMinutes), LENGTHS.map(::inWords) + CUSTOM) { index ->
        custom = index == LENGTHS.size
        LENGTHS.getOrNull(index)?.let(::choose)
    }
    if (custom) Hours(choices.chatMinutes, ::choose)
    SwitchRow("Save simple commands too", "Timers, opening apps and whatever else the launcher does without the AI", choices.saveCommands) { on(Event.Choose(choices.copy(saveCommands = it))) }
    Words("A conversation is copied once it has been quiet for ten minutes. If you go on with a chat on your server, the launcher leaves it alone and begins a new one.")
}

/** The person's own length in hours; what isn't a length changes nothing. */
@Composable
private fun Hours(minutes: Int, onChoose: (Int) -> Unit) {
    var text by rememberSaveable { mutableStateOf(hours(minutes)) }
    val wrong = minutesIn(text) == null
    OutlinedTextField(
        text, { text = it; minutesIn(it)?.let(onChoose) }, Modifier.fillMaxWidth(), label = { Text("Hours") }, singleLine = true, isError = wrong,
        supportingText = if (wrong) { { Text("Enter hours, such as 6 or 1.5, up to $MOST_HOURS") } } else null,
        keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Decimal),
    )
}

/** 90 as "1.5 hours". */
internal fun inWords(minutes: Int): String = when {
    minutes < 60 -> "$minutes minutes"
    minutes == 60 -> "1 hour"
    minutes == DAY -> "1 day"
    minutes > DAY && minutes % DAY == 0 -> "${minutes / DAY} days"
    else -> "${hours(minutes)} hours"
}

private fun hours(minutes: Int): String = BigDecimal(minutes).divide(BigDecimal(60), 2, RoundingMode.HALF_UP).stripTrailingZeros().toPlainString()

/** The minutes in [hours] as someone writes them; null when that is no length of time. */
internal fun minutesIn(hours: String): Int? = hours.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 && it <= MOST_HOURS }?.let { Math.round(it * 60).toInt().coerceAtLeast(1) }

private const val DAY = 24 * 60
private const val MOST_HOURS = 999
private const val CUSTOM = "Custom"
private val LENGTHS = listOf(15, 30, 60, 2 * 60, 4 * 60, 8 * 60, 16 * 60, DAY, 2 * DAY, 3 * DAY, 4 * DAY, 5 * DAY)

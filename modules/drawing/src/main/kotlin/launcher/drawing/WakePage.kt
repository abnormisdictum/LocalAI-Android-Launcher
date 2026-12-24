package launcher.drawing

import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.View
import launcher.contracts.Wake

/** The words that wake the launcher, and when it listens for them. */
@Composable
internal fun WakePage(view: View, on: (Event) -> Unit) = PageOf("Wake word", { on(Event.Go(Page.SETTINGS)) }) {
    val choices = view.choices
    var words by rememberSaveable { mutableStateOf(choices.wakeWords) }
    if (view.notice.isNotEmpty()) Text(view.notice, style = Type.body, color = LocalPalette.current.accent)
    Words("Say it, then what you want: “${choices.wakeWords}, set a timer for five minutes”.")
    OutlinedTextField(words, { words = it.take(MOST_LETTERS) }, Modifier.fillMaxWidth(), label = { Text("Your wake word") }, singleLine = true, textStyle = Type.body)
    Words(advice(words))
    if (fits(words) && words.trim() != choices.wakeWords) WideButton("Save", Modifier.fillMaxWidth(), strong = true) { on(Event.Choose(choices.copy(wakeWords = words.trim()))) }
    WHEN.forEach { (wake, text) -> ChoiceRow(text.first, text.second, wake == choices.wake) { on(Event.Choose(choices.copy(wake = wake))) } }
    Words("A small model on this phone listens for it. Until it hears the word, nothing is kept or sent anywhere. It doesn't listen while the phone is locked.")
}

/** English letters only, as that is what the model knows; and long enough that ordinary talk doesn't wake it. */
internal fun fits(words: String): Boolean = words.count(Char::isLetter) >= FEWEST_LETTERS && words.all { it.isLetter() || it in " '" }

private fun advice(words: String) = if (fits(words)) "Two or three words work best, such as “Hey Luna”." else "Use at least $FEWEST_LETTERS letters, and no digits or signs."

private const val FEWEST_LETTERS = 5
private const val MOST_LETTERS = 30

private val WHEN = listOf(
    Wake.NEVER to ("Off" to "Tap the microphone to speak"),
    Wake.ON_SCREEN to ("On the home screen" to "Only while this launcher is open"),
    Wake.ALWAYS to ("In every app" to "Whenever the phone is unlocked. Uses more battery, and Android shows that the microphone is on. This launcher must be your home app"),
)

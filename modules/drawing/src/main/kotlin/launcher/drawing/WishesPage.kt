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
import androidx.compose.ui.text.input.KeyboardCapitalization
import launcher.contracts.Event
import launcher.contracts.Page
import launcher.contracts.View

/** Where the person writes how the AI should talk and behave. The examples are only a start: a tap adds one to the text. */
@Composable
internal fun WishesPage(view: View, on: (Event) -> Unit) = PageOf("How the AI treats you", { on(Event.Go(Page.SETTINGS)) }) {
    var wishes by rememberSaveable { mutableStateOf(view.choices.wishes) }
    Words("Write it as you would tell a person. The AI reads this before every answer.")
    OutlinedTextField(
        wishes, { wishes = it.take(MOST_LETTERS) }, Modifier.fillMaxWidth(), label = { Text("Your wishes") }, textStyle = Type.body, minLines = 5,
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences),
    )
    WideButton("Save", Modifier.fillMaxWidth(), strong = true) { on(Event.Choose(view.choices.copy(wishes = wishes.trim()))); on(Event.Go(Page.SETTINGS)) }
    EXAMPLES.forEach { example -> SettingRow(example, "Tap to add", { wishes = added(wishes, example) }) }
    Words("Whatever you write, calls and messages still wait for your yes.")
}

/** [wishes] with [example] on a line of its own, once. */
internal fun added(wishes: String, example: String): String = if (example in wishes) wishes else "$wishes\n$example".trim().take(MOST_LETTERS)

private const val MOST_LETTERS = 1_000

private val EXAMPLES = listOf("Be warm and friendly.", "Answer in as few words as you can.", "Explain things step by step.", "Call me by my first name.")

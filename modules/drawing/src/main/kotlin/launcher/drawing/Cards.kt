package launcher.drawing

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import launcher.contracts.Card
import launcher.contracts.Event

/** A question that waits for a tap or a spoken answer. */
@Composable
internal fun CardOnScreen(card: Card, on: (Event) -> Unit) {
    Column(
        Modifier.fillMaxWidth().raised(RoundedCornerShape(28.dp)).padding(20.dp).semantics { liveRegion = LiveRegionMode.Polite },
        Arrangement.spacedBy(14.dp),
    ) {
        when (card) {
            is Card.Confirm -> Confirm(card, on)
            is Card.Choose -> Choose(card, on)
        }
    }
}

@Composable
private fun Confirm(card: Card.Confirm, on: (Event) -> Unit) {
    Heading(card.title)
    // Everything that will be sent can be read before the yes, however long it is.
    Column(Modifier.heightIn(max = 240.dp).verticalScroll(rememberScrollState()), Arrangement.spacedBy(10.dp)) {
        card.details.forEach { (label, value) ->
            Column {
                Text(label, style = Type.small, color = LocalPalette.current.soft)
                Text(value, style = Type.body, color = LocalPalette.current.ink)
            }
        }
    }
    Row(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
        WideButton(card.yes, Modifier.weight(1f), strong = true) { on(Event.Answer(true)) }
        WideButton(card.no, Modifier.weight(1f)) { on(Event.Answer(false)) }
    }
    Text("Tap, or press the microphone and say yes or no.", style = Type.small, color = LocalPalette.current.soft)
}

@Composable
private fun Choose(card: Card.Choose, on: (Event) -> Unit) {
    Heading(card.title)
    card.options.forEachIndexed { index, option -> WideButton("${index + 1}   $option", Modifier.fillMaxWidth()) { on(Event.Pick(index)) } }
    WideButton("None of these", Modifier.fillMaxWidth()) { on(Event.Answer(false)) }
}

@Composable
private fun Heading(text: String) = Text(text, Modifier.semantics { heading() }, style = Type.answer, color = LocalPalette.current.ink)

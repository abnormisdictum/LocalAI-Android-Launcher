package launcher.drawing

import androidx.compose.foundation.layout.Box
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue

/** A row that shows what is [chosen] and opens the list of [options]. */
@Composable
internal fun DropDown(title: String, chosen: String, options: List<String>, onChoose: (Int) -> Unit) {
    var open by rememberSaveable { mutableStateOf(false) }
    SettingRow(title, chosen, { open = true }) {
        Box {
            Icon(Icons.down, null, tint = LocalPalette.current.accent)
            DropdownMenu(open, { open = false }) {
                options.forEachIndexed { index, option -> DropdownMenuItem({ Text(option, style = Type.body) }, { open = false; onChoose(index) }) }
            }
        }
    }
}

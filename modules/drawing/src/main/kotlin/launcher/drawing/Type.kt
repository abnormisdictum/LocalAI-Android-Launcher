package launcher.drawing

import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp

/** The two typefaces, both packed into the app, and how each kind of text is set. */
@OptIn(ExperimentalTextApi::class)
internal object Type {
    private fun font(file: Int, weight: Int) = Font(file, FontWeight(weight), variationSettings = FontVariation.Settings(FontVariation.weight(weight)))

    private val display = FontFamily(font(R.font.bricolage_grotesque, 500), font(R.font.bricolage_grotesque, 600))
    private val words = FontFamily(font(R.font.hanken_grotesk, 400), font(R.font.hanken_grotesk, 600))

    val clock = TextStyle(fontFamily = display, fontWeight = FontWeight(500), fontSize = 64.sp, lineHeight = 64.sp, letterSpacing = (-0.03).em)
    val title = TextStyle(fontFamily = display, fontWeight = FontWeight(600), fontSize = 40.sp, lineHeight = 45.sp, letterSpacing = (-0.02).em)
    val answer = TextStyle(fontFamily = display, fontWeight = FontWeight(500), fontSize = 26.sp, lineHeight = 34.sp, letterSpacing = (-0.01).em)
    val body = TextStyle(fontFamily = words, fontSize = 17.sp, lineHeight = 25.sp)
    val strong = body.copy(fontWeight = FontWeight(600))
    val button = strong.copy(fontSize = 16.sp)
    val small = body.copy(fontSize = 14.sp, lineHeight = 20.sp)
}

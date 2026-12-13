package de.oscar.tagesplan.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontStyle
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.R

/** Ruhige, leicht warme Neutraltöne auf fast schwarzem, kühlem Grund. */
object Ink {
    val Background = Color(0xFF0D0E10)
    val Primary = Color(0xFFEDE9E2)    // Titel
    val Secondary = Color(0xFF9A958E)  // Zeiten, Hinweise
    val Tertiary = Color(0xFF5C5955)   // Beschriftungen
    val Hairline = Color(0xFF1F2024)   // Linien, leere Leisten
}

// Instrument Serif: schmale, ausdrucksstarke Display-Serif für den großen Blocknamen.
private val Serif = FontFamily(
    Font(R.font.instrument_serif, FontWeight.Normal),
    Font(R.font.instrument_serif_italic, FontWeight.Normal, FontStyle.Italic),
)

// Space Grotesk (variable): technische Grotesk für Zahlen und Beschriftungen.
@OptIn(ExperimentalTextApi::class)
private fun grotesk(weight: Int) = Font(
    R.font.space_grotesk,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

private val Grotesk = FontFamily(grotesk(300), grotesk(400), grotesk(500))

/** Feste Schrifthierarchie der App. */
object Type {
    // 64sp: "Aufstehen" passt auf schmalen Handys noch in eine Zeile.
    val Title = TextStyle(fontFamily = Serif, fontSize = 64.sp, lineHeight = 0.98.em, letterSpacing = (-0.01).em)
    val Hint = TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontSize = 20.sp, lineHeight = 1.25.em)
    val NextTitle = TextStyle(fontFamily = Serif, fontSize = 34.sp, lineHeight = 1.05.em)
    val RowTitle = TextStyle(fontFamily = Serif, fontSize = 24.sp, lineHeight = 1.1.em)
    val RowHint = TextStyle(fontFamily = Serif, fontStyle = FontStyle.Italic, fontSize = 15.sp, lineHeight = 1.25.em)

    /** Zahlen mit festen Ziffernbreiten, damit nichts springt. */
    val Countdown = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight(300), fontSize = 48.sp, fontFeatureSettings = "tnum", letterSpacing = (-0.02).em)
    val Clock = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Normal, fontSize = 15.sp, fontFeatureSettings = "tnum")
    val Label = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Medium, fontSize = 11.sp, letterSpacing = 0.22.em)
    val Unit = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Normal, fontSize = 17.sp)
}

/** Die App ist bewusst immer dunkel. */
@Composable
fun TagesplanTheme(content: @Composable () -> Unit) {
    MaterialTheme(
        colorScheme = darkColorScheme(
            background = Ink.Background,
            surface = Ink.Background,
            onBackground = Ink.Primary,
            onSurface = Ink.Primary,
            primary = Ink.Primary,
        ),
        content = content,
    )
}

/*
 * Farben, Schriften und Material-Theme.
 */
package de.oscar.tagesplan.global.ui.theme

import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.darkColorScheme
import androidx.compose.runtime.Composable
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.ExperimentalTextApi
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.font.Font
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontVariation
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.R

/** Space Grotesk für Text */
private val Grotesk = FontFamily(grotesk(400), grotesk(500), grotesk(600))

/** JetBrains Mono für Uhrzeiten und Zahlen */
private val Mono = FontFamily(mono(300), mono(400), mono(500))

/** Kühle, neutrale Töne auf fast schwarzem, leicht bläulichem Grund. */
object Ink {
    /** Fast schwarzer, leicht bläulicher Grund */
    val Background = Color(0xFF0A0C10)
    val Surface = Color(0xFF11141A)    // Karten, Eingabefelder
    val Primary = Color(0xFFE8ECF2)    // Titel
    val Secondary = Color(0xFF8A93A3)  // Zeiten, Hinweise
    val Tertiary = Color(0xFF505867)   // Beschriftungen
    val Hairline = Color(0xFF1D222B)   // Linien
    val Track = Color(0xFF232935)      // leerer Teil der Sanduhr-Leiste
}

/** Kräftige Blockfarben, alle gut lesbar auf [Ink.Background]. Reihenfolge = Auswahl im Editor. */
object BlockColors {
    /** Blockfarbe Orange */
    val Orange = Color(0xFFFF9F1C)
    /** Blockfarbe Violett */
    val Violet = Color(0xFFB084FF)
    /** Blockfarbe Grün */
    val Green = Color(0xFF2BD99F)
    /** Blockfarbe Blau */
    val Blue = Color(0xFF3D9BFF)
    /** Blockfarbe Rot */
    val Red = Color(0xFFFF4D5E)
    /** Blockfarbe Magenta */
    val Magenta = Color(0xFFF15BB5)
    /** Blockfarbe Limette */
    val Lime = Color(0xFFA3E635)
    /** Blockfarbe Gelb */
    val Yellow = Color(0xFFFFD60A)
    /** Blockfarbe Cyan, zugleich Standard-Akzent */
    val Cyan = Color(0xFF22D3EE)
    /** Blockfarbe Indigo */
    val Indigo = Color(0xFF6C7BFF)
    // Seit 1.11.1: fünf Zwischentöne, damit jeder Block des Standardplans einen eigenen Farbton hat.
    val Coral = Color(0xFFFF7A5C)
    /** Blockfarbe Frühlingsgrün */
    val Spring = Color(0xFF5EEA7A)
    /** Blockfarbe Türkis, auch die Münze */
    val Teal = Color(0xFF14C8B4)
    /** Blockfarbe Lila */
    val Purple = Color(0xFFD06CFF)
    /** Blockfarbe Rosa */
    val Rose = Color(0xFFFF6B9A)
    /** Alle 15 Blockfarben; die Reihenfolge ist die der Farbwahl */
    val All = listOf(Coral, Orange, Yellow, Lime, Spring, Green, Teal, Cyan, Blue, Indigo, Violet, Purple, Magenta, Rose, Red)
}

/** Feste Schrifthierarchie der App. */
object Type {
    /** Überschrift */
    val Title = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight(500), fontSize = 52.sp, lineHeight = 1.0.em, letterSpacing = (-0.03).em)
    /** Erklärender Text */
    val Hint = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Normal, fontSize = 17.sp, lineHeight = 1.35.em)
    /** Name des nächsten Blocks und Datumszeilen */
    val NextTitle = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight(500), fontSize = 26.sp, lineHeight = 1.1.em, letterSpacing = (-0.02).em)
    /** Titel einer Zeile */
    val RowTitle = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight(500), fontSize = 19.sp, lineHeight = 1.2.em, letterSpacing = (-0.01).em)
    /** Zweite Zeile darunter */
    val RowHint = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Normal, fontSize = 14.sp, lineHeight = 1.3.em)

    /** Restzeit */
    val Countdown = TextStyle(fontFamily = Mono, fontWeight = FontWeight(300), fontSize = 44.sp, letterSpacing = (-0.04).em)
    /** Uhrzeiten und Zahlen in Listen */
    val Clock = TextStyle(fontFamily = Mono, fontWeight = FontWeight.Normal, fontSize = 13.sp)
    /** Kleine Beschriftung in Versalien */
    val Label = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight(600), fontSize = 11.sp, letterSpacing = 0.18.em)
    /** Einheit neben Zahlen */
    val Unit = TextStyle(fontFamily = Grotesk, fontWeight = FontWeight.Normal, fontSize = 15.sp)
}

/**
 * Die App ist bewusst immer dunkel.
 *
 * @param content Inhalt
 */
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

// Space Grotesk (variable): Text und Beschriftungen.
/**
 * Space Grotesk in einer Stärke.
 *
 * @param weight Schriftstärke
 * @return Schriftschnitt
 */
@OptIn(ExperimentalTextApi::class)
private fun grotesk(weight: Int) = Font(
    R.font.space_grotesk,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

// JetBrains Mono (variable): alle Uhrzeiten und Zahlen, feste Ziffernbreiten.
/**
 * JetBrains Mono in einer Stärke.
 *
 * @param weight Schriftstärke
 * @return Schriftschnitt
 */
@OptIn(ExperimentalTextApi::class)
private fun mono(weight: Int) = Font(
    R.font.jetbrains_mono,
    FontWeight(weight),
    variationSettings = FontVariation.Settings(FontVariation.weight(weight)),
)

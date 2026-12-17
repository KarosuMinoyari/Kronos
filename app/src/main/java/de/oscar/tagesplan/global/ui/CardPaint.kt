/*
 * Rahmenfarben und Verläufe.
 */
package de.oscar.tagesplan.global.ui

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import de.oscar.tagesplan.global.ui.theme.BlockColors

/** Feste Akzentfarbe der Sperrbildschirm-Karte, solange keine andere Rahmenfarbe gewählt ist. */
val DefaultCardAccent: Color = BlockColors.Cyan

/** Farbtöne je Shop-ID (siehe global/daten/Shop.kt). */
private val CardPaints: Map<String, CardPaint> = mapOf(
    "color_cyan" to solid(DefaultCardAccent),
    "color_white" to solid(Color(0xFFE8ECF2)),
    "color_violet" to solid(BlockColors.Violet),
    "color_orange" to solid(BlockColors.Orange),
    "color_green" to solid(BlockColors.Green),
    "color_red" to solid(BlockColors.Red),
    "grad_lagoon" to CardPaint(listOf(Color(0xFF3D7BFF), Color(0xFF22D3EE), Color(0xFF2BD99F)), accent = Color(0xFF22D3EE)),
    "grad_candy" to CardPaint(listOf(Color(0xFF7CC8FF), Color(0xFFF58FD0)), accent = Color(0xFF9FD4FF)),
    "grad_sunset" to CardPaint(listOf(Color(0xFFFF4D5E), Color(0xFFFF9F1C), Color(0xFFFFD60A)), accent = Color(0xFFFF9F1C)),
    "grad_nebula" to CardPaint(listOf(Color(0xFF8B6CFF), Color(0xFFF15BB5)), accent = Color(0xFFB084FF)),
    "grad_spring" to CardPaint(listOf(Color(0xFF2BD99F), Color(0xFFA3E635), Color(0xFFFFD60A)), accent = Color(0xFFA3E635)),
    "grad_chrome" to CardPaint(listOf(Color(0xFF7D8796), Color(0xFFE8ECF2), Color(0xFFA9B3C2)), accent = Color(0xFFC9D1DC)),
    "grad_rainbow" to CardPaint(
        listOf(Color(0xFFFF4D5E), Color(0xFFFF9F1C), Color(0xFFFFD60A), Color(0xFF2BD99F), Color(0xFF22D3EE), Color(0xFF6C7BFF), Color(0xFFB084FF)),
        accent = Color(0xFFE8ECF2),
    ),
)

/** Für Tests: zu welchen IDs es einen Farbton gibt. */
internal val CardPaintIds: Set<String> get() = CardPaints.keys

/**
 * Farbe von Rahmen, Sanduhr und Akzenten der Karte. Eine Farbe = einfarbig, mehrere = Verlauf entlang der Kontur.
 * [accent] färbt Restzeit und Marken (immer einfarbig, gut lesbar).
 *
 * @property stops Farbstopps des Verlaufs
 * @property accent Akzentfarbe
 */
data class CardPaint(val stops: List<Color>, val accent: Color = stops.first()) {
    val isGradient get() = stops.size > 1

    /** Senkrechter Verlauf für Sanduhr-Leiste und Farbfelder. */
    val vertical: Brush get() = if (isGradient) Brush.verticalGradient(stops) else Brush.verticalGradient(listOf(accent, accent))
}

/**
 * Farbe zur Shop-ID; unbekannte IDs fallen auf [DefaultCardAccent] zurück.
 *
 * @param colorId Shop-ID der Rahmenfarbe
 * @return Rahmenfarbe
 */
fun cardPaint(colorId: String): CardPaint = CardPaints[colorId] ?: solid(DefaultCardAccent)

/**
 * Einfarbige Rahmenfarbe.
 *
 * @param c Farbe
 * @return Rahmenfarbe
 */
private fun solid(c: Color) = CardPaint(listOf(c))

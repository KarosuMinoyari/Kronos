/*
 * Bausteine des Baukastens.
 */
package de.oscar.tagesplan.tagesplan.daten

import androidx.compose.ui.graphics.Color
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.ui.theme.BlockColors
import java.time.LocalTime

/** Titel des Bausteins, nach dessen Ablegen gleich der Editor aufgeht. */
const val CustomPaletteTitle = "Eigener Block"

/** Bausteine im Kalender-Baukasten. Erweitern: Zeile hinzufügen. */
val Palette: List<PaletteBlock> = listOf(
    PaletteBlock("Schlafen", 480, BlockColors.Indigo, points = 30),
    PaletteBlock("Aufstehen", 15, BlockColors.Orange, points = 20),
    PaletteBlock("Lernen", 90, BlockColors.Green, points = 20),
    PaletteBlock("Uni", 240, BlockColors.Blue),
    PaletteBlock("Mensa", 30, BlockColors.Red),
    PaletteBlock("Nap", 20, BlockColors.Magenta, hint = "Wecker stellen"),
    PaletteBlock("Sport", 60, BlockColors.Orange),
    PaletteBlock("Essen", 30, BlockColors.Red),
    PaletteBlock("Duschen", 15, BlockColors.Cyan),
    PaletteBlock("Lesen", 30, BlockColors.Violet),
    PaletteBlock("Discord und frei", 120, BlockColors.Lime),
    PaletteBlock("Handy weg", 30, BlockColors.Cyan),
    PaletteBlock("Licht dimmen", 60, BlockColors.Yellow),
    PaletteBlock(CustomPaletteTitle, 30, BlockColors.Indigo),
)

/**
 * Baustein in der Palette des Baukastens: Name, Standarddauer in Minuten, Farbe.
 *
 * @property title Titel
 * @property minutes Länge in Minuten
 * @property color Farbe
 * @property hint kurzer Hinweistext
 * @property points Punkte
 */
data class PaletteBlock(val title: String, val minutes: Int, val color: Color, val hint: String? = null, val points: Int = 0) {
    /**
     * Baustein als neuer Block.
     *
     * @return Block
     */
    fun toBlock() = PlanBlock(title, LocalTime.MIDNIGHT, hint, color, points)
}

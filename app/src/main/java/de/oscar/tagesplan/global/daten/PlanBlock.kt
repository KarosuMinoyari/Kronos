/*
 * Datenmodell eines Blocks im Tagesplan.
 */
package de.oscar.tagesplan.global.daten

import androidx.compose.ui.graphics.Color
import java.time.LocalTime

/**
 * Ein Abschnitt des Tagesplans. Er beginnt um [start] und läuft bis zum Start
 * des nächsten Blocks (auch über Mitternacht hinweg). [color] ist die Akzentfarbe
 * des Blocks auf dem dunklen Hintergrund. [points] gibt es für „Erledigt“ (0 = kein Knopf).
 * [alarm]: Wecker zum Ende des Blocks (nur Vorlage-Blöcke im Wochenplan, Feld „wecker“).
 *
 * @property title Titel
 * @property start Beginn
 * @property hint kurzer Hinweistext
 * @property color Farbe
 * @property points Punkte
 * @property alarm true = am Blockende klingeln
 */
data class PlanBlock(
    val title: String,
    val start: LocalTime,
    val hint: String? = null,
    val color: Color = Color(0xFF8A93A3),
    val points: Int = 0,
    val alarm: Boolean = false,
)

/**
 * Standard-Punkte nach Name: Lernen 20, Aufstehen 20 (Wecker), Schlafen 30 (Schlaf-Wertung), sonst 0. Gilt auch für alte gespeicherte Pläne ohne Punktefeld.
 *
 * @param title Titel
 * @return 20 für Lernen, Aufstehen; 30 für Schlafen; sonst 0
 */
fun defaultPointsFor(title: String): Int {
    val t = title.trim()
    return when {
        t.equals("Lernen", ignoreCase = true) -> 20
        t.startsWith("Aufstehen", ignoreCase = true) -> 20
        t.startsWith("Schlafen", ignoreCase = true) -> 30
        else -> 0
    }
}

package de.oscar.tagesplan.data

import androidx.compose.ui.graphics.Color
import java.time.LocalTime

/**
 * Ein Abschnitt des Tagesplans. Er beginnt um [start] und läuft bis zum Start
 * des nächsten Blocks (auch über Mitternacht hinweg). [color] ist die Akzentfarbe
 * des Blocks auf dem dunklen Hintergrund. [points] gibt es für „Erledigt“ (0 = kein Knopf).
 */
data class PlanBlock(
    val title: String,
    val start: LocalTime,
    val hint: String? = null,
    val color: Color = Color(0xFF8A93A3),
    val points: Int = 0,
)

/** Standard-Punkte nach Name: Lernblöcke bringen 20, alles andere 0. Gilt für alte gespeicherte Pläne ohne Punktefeld. */
fun defaultPointsFor(title: String): Int = if (title.trim().equals("Lernen", ignoreCase = true)) 20 else 0

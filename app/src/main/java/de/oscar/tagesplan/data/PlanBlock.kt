package de.oscar.tagesplan.data

import androidx.compose.ui.graphics.Color
import java.time.LocalTime

/**
 * Ein Abschnitt des Tagesplans. Er beginnt um [start] und läuft bis zum Start
 * des nächsten Blocks (auch über Mitternacht hinweg). [color] ist die Akzentfarbe
 * des Blocks auf dem dunklen Hintergrund.
 */
data class PlanBlock(
    val title: String,
    val start: LocalTime,
    val hint: String? = null,
    val color: Color = Color(0xFF8A93A3),
)

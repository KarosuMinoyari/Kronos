package de.oscar.tagesplan.data

import java.time.LocalTime

/**
 * Ein Abschnitt des Tagesplans. Er beginnt um [start] und läuft bis zum Start
 * des nächsten Blocks (auch über Mitternacht hinweg).
 */
data class PlanBlock(
    val title: String,
    val start: LocalTime,
    val hint: String? = null,
)

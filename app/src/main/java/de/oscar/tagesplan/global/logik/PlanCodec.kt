/*
 * Speicherformat und Prüfung des Tagesplans.
 */
package de.oscar.tagesplan.global.logik

import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.toArgb
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.defaultPointsFor
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import java.time.LocalTime

/** Speicherformat und Prüfung des Tagesplans. */
object PlanCodec {
    /** Höchste Punktzahl je Block. */
    const val MAX_BLOCK_POINTS = 999

    /**
     * Plan als Text: eine Zeile pro Block, Felder durch Tab getrennt:
     * Startzeit (HH:mm), Farbe (ARGB hex), Titel, Hinweis (leer = keiner), Punkte.
     * Alte Zeilen ohne Punkte (vor 1.10.0) bekommen [defaultPointsFor] (Lernen = 20).
     *
     * @param plan Blöcke des Tagesplans
     * @return eine Zeile je Block
     */
    fun encodePlan(plan: List<PlanBlock>): String = plan.joinToString("\n") { b ->
        listOf(formatClock(b.start), "%08X".format(b.color.toArgb()), clean(b.title), clean(b.hint.orEmpty()), b.points.toString()).joinToString("\t")
    }

    /**
     * Gegenstück zu [encodePlan]; null, wenn der Text kaputt oder der Plan ungültig ist.
     *
     * @param text Text
     * @return Plan oder null
     */
    fun decodePlan(text: String): List<PlanBlock>? = runCatching {
        text.lines().filter { it.isNotBlank() }.map { line ->
            val f = line.split("\t")
            PlanBlock(
                title = f[2],
                start = LocalTime.parse(f[0]),
                hint = f.getOrNull(3)?.ifBlank { null },
                color = Color(f[1].toLong(16).toInt()),
                points = f.getOrNull(4)?.toIntOrNull()?.coerceIn(0, MAX_BLOCK_POINTS) ?: defaultPointsFor(f[2]),
            )
        }
    }.getOrNull()?.takeIf { validatePlan(it) == null }

    /**
     * Fehlertext für die Oberfläche, oder null, wenn der Plan gültig ist.
     *
     * @param plan Blöcke des Tagesplans
     * @return Fehlertext oder null
     */
    fun validatePlan(plan: List<PlanBlock>): String? = when {
        plan.isEmpty() -> "Der Plan braucht mindestens einen Block."
        plan.any { it.title.isBlank() } -> "Jeder Block braucht einen Namen."
        plan.groupBy { it.start }.any { it.value.size > 1 } -> "Zwei Blöcke beginnen zur selben Zeit."
        else -> null
    }

    /**
     * Uhrzeit aus Eingabe wie "6:15", "06:15" oder "0615"; null bei Unsinn.
     *
     * @param input aktuelle Eingabe
     * @return Uhrzeit oder null
     */
    fun parseClock(input: String): LocalTime? {
        val digits = input.filter { it.isDigit() }
        val (h, m) = when {
            ':' in input -> input.split(':').let { it[0].trim() to it.getOrElse(1) { "" }.trim() }
            digits.length in 3..4 -> digits.dropLast(2) to digits.takeLast(2)
            digits.length in 1..2 -> digits to "0"
            else -> return null
        }
        val hour = h.toIntOrNull() ?: return null
        val minute = m.toIntOrNull() ?: return null
        return if (hour in 0..23 && minute in 0..59) LocalTime.of(hour, minute) else null
    }

    // Tab und Zeilenumbruch würden das Format zerlegen.
    /**
     * Entfernt Zeilenumbrüche und Tabs.
     *
     * @param s Text
     * @return bereinigter Text
     */
    private fun clean(s: String) = s.replace(Regex("[\\t\\r\\n]+"), " ").trim()
}

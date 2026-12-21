/*
 * Zeitregeln des Nachtmodus.
 */
package de.oscar.tagesplan.nachtmodus.logik

import java.time.LocalDateTime
import java.time.LocalTime

/** Zeitregeln des Nachtmodus. */
object NightMode {
    /** Start der Nachtuhr, wenn nichts eingestellt ist */
    val DEFAULT_CLOCK_FROM: LocalTime = LocalTime.of(21, 30)

    /** Start der App-Sperre, wenn nichts eingestellt ist */
    val DEFAULT_LOCK_FROM: LocalTime = LocalTime.of(22, 0)

    /** Wählbare Helligkeiten der Nachtuhr in Prozent, die erste ist der Standard. */
    val CLOCK_BRIGHTNESS_STEPS = listOf(1, 10, 30, 100)

    /**
     * Nächste Helligkeit der Nachtuhr beim Antippen (reihum).
     *
     * @param current aktuelle Helligkeit in Prozent
     * @return nächste Stufe; ein unbekannter Wert springt auf die erste
     */
    fun nextBrightness(current: Int): Int {
        val i = CLOCK_BRIGHTNESS_STEPS.indexOf(current)
        return CLOCK_BRIGHTNESS_STEPS[(i + 1) % CLOCK_BRIGHTNESS_STEPS.size]
    }

    /** Ende der Nacht ohne Block „Aufstehen“ im Plan. */
    val NIGHT_END_FALLBACK: LocalTime = LocalTime.of(6, 0)

    /**
     * Liegt [now] in [from, to), auch über Mitternacht? Gleiche Zeiten = nie.
     *
     * @param now aktueller Zeitpunkt
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     * @return true, wenn in der Nacht
     */
    fun inNight(now: LocalTime, from: LocalTime, to: LocalTime): Boolean = when {
        from == to -> false
        from < to -> now >= from && now < to
        else -> now >= from || now < to
    }

    /**
     * Nächstes [from] echt nach [now].
     *
     * @param now aktueller Zeitpunkt
     * @param from Anfang bzw. Ausgangswert
     * @return Zeitpunkt
     */
    fun nextStart(now: LocalDateTime, from: LocalTime): LocalDateTime {
        val today = now.toLocalDate().atTime(from)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /**
     * Versatz gegen Einbrennen in Schritten (je -2..2), wechselt alle 3 Minuten.
     *
     * @param minute Minute seit Mitternacht
     * @return Versatz (x, y)
     */
    fun burnInStep(minute: Long): Pair<Int, Int> {
        val k = minute / 3
        return (k % 5 - 2).toInt() to (k / 5 % 5 - 2).toInt()
    }
}

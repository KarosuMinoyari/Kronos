package de.oscar.tagesplan.logic

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * Andere Tage im Kalender (seit 1.47.0): Wochenleiste Mo–So um den gewählten Tag und eine kurze Beschriftung relativ zu heute.
 */

/** Die sieben Tage Mo–So der Woche, in der [date] liegt. */
fun weekOf(date: LocalDate): List<LocalDate> = date.with(DayOfWeek.MONDAY).let { mon -> (0L until 7L).map(mon::plusDays) }

/** „Heute“, „Morgen“, „Gestern“, „In 3 Tagen“, „Vor 5 Tagen“. */
fun relativeDayLabel(date: LocalDate, today: LocalDate): String = when (val d = ChronoUnit.DAYS.between(today, date)) {
    0L -> "Heute"
    1L -> "Morgen"
    -1L -> "Gestern"
    else -> if (d > 0) "In $d Tagen" else "Vor ${-d} Tagen"
}

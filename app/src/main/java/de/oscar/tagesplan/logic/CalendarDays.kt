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

/** Ansicht des Kalenders (seit 1.51.0): ein Tag als Liste, drei Tage oder die Woche Mo–So als Spalten. Namen nie ändern (gespeichert). */
enum class CalendarSpan(val days: Int, val label: String) { Day(1, "Tag"), Three(3, "3 Tage"), Week(7, "Woche") }

/** Die gezeigten Tage: [date] allein, drei ab [date] oder die Woche Mo–So, in der [date] liegt. */
fun shownDays(date: LocalDate, span: CalendarSpan): List<LocalDate> = when (span) {
    CalendarSpan.Day -> listOf(date)
    CalendarSpan.Three -> (0L until 3L).map(date::plusDays)
    CalendarSpan.Week -> weekOf(date)
}

private val MONTHS = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")

/** Zeitraum als Überschrift: „14.–20. Dezember“, „28. Dezember – 3. Januar“; mit Jahr, wenn es nicht [thisYear] ist. */
fun rangeLabel(days: List<LocalDate>, thisYear: Int): String {
    val a = days.first()
    val b = days.last()
    fun month(d: LocalDate) = MONTHS[d.monthValue - 1]
    val year = if (b.year != thisYear || a.year != thisYear) " ${b.year}" else ""
    return when {
        a == b -> "${a.dayOfMonth}. ${month(a)}$year"
        a.month == b.month && a.year == b.year -> "${a.dayOfMonth}.–${b.dayOfMonth}. ${month(b)}$year"
        else -> "${a.dayOfMonth}. ${month(a)} – ${b.dayOfMonth}. ${month(b)}$year"
    }
}

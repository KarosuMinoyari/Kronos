/*
 * Andere Tage im Kalender: welche Tage eine Ansicht zeigt und wie sie beschriftet sind. Genutzt vom Kalender
 * (tagesplan/ui/CalendarScreen.kt); die gewählte Ansicht speichert der ViewStore.
 */
package de.oscar.tagesplan.global.logik

import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Ansicht des Kalenders: ein Tag als Liste, drei Tage oder die Woche Mo–So als Spalten. Namen nie ändern (gespeichert).
 *
 * @property days Zahl der Tage (auch die Sprungweite)
 * @property label Anzeigename
 */
enum class CalendarSpan(val days: Int, val label: String) { Day(1, "Tag"), Three(3, "3 Tage"), Week(7, "Woche") }

/** Tage und Beschriftungen des Kalenders. */
object CalendarRules {
    /** Monatsnamen für die Überschrift eines Zeitraums. */
    private val months = listOf("Januar", "Februar", "März", "April", "Mai", "Juni", "Juli", "August", "September", "Oktober", "November", "Dezember")

    /**
     * Die Woche eines Datums.
     *
     * @param date Datum
     * @return die sieben Tage Mo–So
     */
    fun weekOf(date: LocalDate): List<LocalDate> = date.with(DayOfWeek.MONDAY).let { mon -> (0L until 7L).map(mon::plusDays) }

    /**
     * Abstand zu heute in Worten („Heute“, „Morgen“, „Vor 5 Tagen“).
     *
     * @param date Datum
     * @param today heutiges Datum
     * @return Text
     */
    fun relativeDayLabel(date: LocalDate, today: LocalDate): String = when (val d = ChronoUnit.DAYS.between(today, date)) {
        0L -> "Heute"
        1L -> "Morgen"
        -1L -> "Gestern"
        else -> if (d > 0) "In $d Tagen" else "Vor ${-d} Tagen"
    }

    /**
     * Die gezeigten Tage einer Ansicht.
     *
     * @param date gewähltes Datum
     * @param span Ansicht
     * @return [date] allein, drei ab [date] oder die Woche um [date]
     */
    fun shownDays(date: LocalDate, span: CalendarSpan): List<LocalDate> = when (span) {
        CalendarSpan.Day -> listOf(date)
        CalendarSpan.Three -> (0L until 3L).map(date::plusDays)
        CalendarSpan.Week -> weekOf(date)
    }

    /**
     * Zeitraum als Überschrift („14.–20. Dezember“, „28. Dezember – 3. Januar 2027“); Jahr nur, wenn nicht [thisYear].
     *
     * @param days Tage in Reihenfolge
     * @param thisYear laufendes Jahr
     * @return Text
     */
    fun rangeLabel(days: List<LocalDate>, thisYear: Int): String {
        val a = days.first()
        val b = days.last()
        /**
         * @param d Datum
         * @return Monatsname
         */
        fun month(d: LocalDate) = months[d.monthValue - 1]
        val year = if (b.year != thisYear || a.year != thisYear) " ${b.year}" else ""
        return when {
            a == b -> "${a.dayOfMonth}. ${month(a)}$year"
            a.month == b.month && a.year == b.year -> "${a.dayOfMonth}.–${b.dayOfMonth}. ${month(b)}$year"
            else -> "${a.dayOfMonth}. ${month(a)} – ${b.dayOfMonth}. ${month(b)}$year"
        }
    }
}

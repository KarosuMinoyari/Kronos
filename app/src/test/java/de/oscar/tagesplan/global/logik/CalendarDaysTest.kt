/* Unit-Tests zu CalendarDays. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.CalendarRules.rangeLabel
import de.oscar.tagesplan.global.logik.CalendarRules.relativeDayLabel
import de.oscar.tagesplan.global.logik.CalendarRules.shownDays
import de.oscar.tagesplan.global.logik.CalendarRules.weekOf
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit-Tests zu CalendarDays; die Testnamen beschreiben den jeweiligen Fall. */
class CalendarDaysTest {
    private val today = LocalDate.of(2026, 12, 16) // Mittwoch

    @Test
    fun weekRunsMondayToSunday() {
        val week = weekOf(today)
        assertEquals(LocalDate.of(2026, 12, 14), week.first())
        assertEquals(LocalDate.of(2026, 12, 20), week.last())
        assertEquals(7, week.size)
        assertEquals(week, weekOf(LocalDate.of(2026, 12, 20))) // Sonntag gehört zur selben Woche
        assertEquals(LocalDate.of(2026, 12, 28), weekOf(LocalDate.of(2027, 1, 1)).first()) // über den Jahreswechsel
    }

    @Test
    fun labelsRelativeToToday() {
        assertEquals("Heute", relativeDayLabel(today, today))
        assertEquals("Morgen", relativeDayLabel(today.plusDays(1), today))
        assertEquals("Gestern", relativeDayLabel(today.minusDays(1), today))
        assertEquals("In 3 Tagen", relativeDayLabel(today.plusDays(3), today))
        assertEquals("Vor 5 Tagen", relativeDayLabel(today.minusDays(5), today))
    }

    @Test
    fun shownDaysPerSpan() {
        assertEquals(listOf(today), shownDays(today, CalendarSpan.Day))
        assertEquals(listOf(today, today.plusDays(1), today.plusDays(2)), shownDays(today, CalendarSpan.Three))
        assertEquals(weekOf(today), shownDays(today, CalendarSpan.Week))
    }

    @Test
    fun rangeLabels() {
        assertEquals("14.–20. Dezember", rangeLabel(weekOf(today), 2026))
        assertEquals("28. Dezember – 3. Januar 2027", rangeLabel(weekOf(LocalDate.of(2027, 1, 1)), 2026))
        assertEquals("16. Dezember", rangeLabel(listOf(today), 2026))
        assertEquals("30. März – 1. April", rangeLabel(shownDays(LocalDate.of(2026, 3, 30), CalendarSpan.Three), 2026))
    }
}

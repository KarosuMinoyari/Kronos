package de.oscar.tagesplan.logic

import org.junit.Assert.assertEquals
import org.junit.Test
import java.time.LocalDate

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
}

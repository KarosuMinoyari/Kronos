package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.data.PlanBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

class NightTest {
    private val day = LocalDate.of(2026, 12, 14)
    private fun night(plan: List<PlanBlock>, h: Int, m: Int, plusDays: Long = 0) = nightAt(plan, day.plusDays(plusDays).atTime(h, m))
    private val tonight = Night(day, LocalTime.of(22, 0))

    @Test fun startsWithTheSleepBlockAndKeepsTheDayAfterMidnight() {
        assertNull(night(DefaultPlan, 21, 59))
        assertEquals(tonight, night(DefaultPlan, 22, 0))
        assertEquals(tonight, night(DefaultPlan, 3, 0, plusDays = 1))
        assertNull(night(DefaultPlan, 5, 30, plusDays = 1)) // ab hier Frühstücks-Fenster
    }

    @Test fun withoutSleepBlockItIsTenOClock() {
        val plan = DefaultPlan.filterNot { it.title == "Schlafen" }
        assertNull(night(plan, 21, 59))
        assertEquals(tonight, night(plan, 22, 0))
        assertEquals(tonight, night(plan, 1, 0, plusDays = 1))
        assertNull(night(plan, 12, 0, plusDays = 1))
    }

    @Test fun sleepBlockAfterMidnightBelongsToTheDayBefore() {
        val plan = DefaultPlan.map { if (it.title == "Schlafen") it.copy(start = LocalTime.of(0, 30)) else it }
        assertEquals(Night(day, LocalTime.of(0, 30)), night(plan, 1, 0, plusDays = 1))
    }
}

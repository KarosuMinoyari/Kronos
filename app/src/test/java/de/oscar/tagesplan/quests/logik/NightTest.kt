/* Unit-Tests zu Night. */
package de.oscar.tagesplan.quests.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.quests.logik.NightRatingRules.nightAt
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit-Tests zu Night; die Testnamen beschreiben den jeweiligen Fall. */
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

package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.data.PlanBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test
import java.time.LocalTime

class PlanCodecTest {

    @Test
    fun standardplan_hinUndZurueck() {
        assertEquals(DefaultPlan, decodePlan(encodePlan(DefaultPlan)))
    }

    @Test
    fun tabsUndUmbruecheImTitelWerdenEntfernt() {
        val plan = listOf(PlanBlock("A\tB\nC", LocalTime.of(8, 0), hint = "x\ny"))
        val back = decodePlan(encodePlan(plan))!!
        assertEquals("A B C", back[0].title)
        assertEquals("x y", back[0].hint)
    }

    @Test
    fun kaputterTextOderUngueltigerPlan_null() {
        assertNull(decodePlan("Unsinn"))
        assertNull(decodePlan(""))
        assertNull(decodePlan("08:00\tFF000000\tA\t\n08:00\tFF000000\tB\t"))
    }

    @Test
    fun validatePlan_meldetFehler() {
        assertNotNull(validatePlan(emptyList()))
        assertNotNull(validatePlan(listOf(PlanBlock(" ", LocalTime.NOON))))
        assertNull(validatePlan(DefaultPlan))
    }

    @Test
    fun parseClock_versteht_gaengigeEingaben() {
        assertEquals(LocalTime.of(6, 15), parseClock("6:15"))
        assertEquals(LocalTime.of(6, 15), parseClock("06:15"))
        assertEquals(LocalTime.of(6, 15), parseClock("0615"))
        assertEquals(LocalTime.of(9, 0), parseClock("9"))
        assertNull(parseClock("24:00"))
        assertNull(parseClock("12:60"))
        assertNull(parseClock(""))
        assertNull(parseClock("abc"))
    }
}

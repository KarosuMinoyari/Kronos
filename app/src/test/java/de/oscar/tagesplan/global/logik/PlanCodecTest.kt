/* Unit-Tests zu PlanCodec. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanCodec.decodePlan
import de.oscar.tagesplan.global.logik.PlanCodec.encodePlan
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import de.oscar.tagesplan.global.logik.PlanCodec.validatePlan
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit-Tests zu PlanCodec; die Testnamen beschreiben den jeweiligen Fall. */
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

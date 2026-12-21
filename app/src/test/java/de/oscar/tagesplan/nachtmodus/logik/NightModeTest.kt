/* Unit-Tests zu NightMode. */
package de.oscar.tagesplan.nachtmodus.logik

import de.oscar.tagesplan.nachtmodus.logik.NightMode
import de.oscar.tagesplan.nachtmodus.logik.NightMode.burnInStep
import de.oscar.tagesplan.nachtmodus.logik.NightMode.inNight
import de.oscar.tagesplan.nachtmodus.logik.NightMode.nextStart
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu NightMode; die Testnamen beschreiben den jeweiligen Fall. */
class NightModeTest {
    private fun t(h: Int, m: Int = 0) = LocalTime.of(h, m)

    @Test
    fun nightWrapsAroundMidnight() {
        assertTrue(inNight(t(22), t(22), t(5, 45)))
        assertTrue(inNight(t(3), t(22), t(5, 45)))
        assertFalse(inNight(t(5, 45), t(22), t(5, 45)))
        assertFalse(inNight(t(21, 59), t(22), t(5, 45)))
        assertTrue(inNight(t(1), t(0, 30), t(6)))
        assertFalse(inNight(t(1), t(6), t(6)))
    }

    @Test
    fun nextStartIsStrictlyLater() {
        val now = LocalDateTime.of(2026, 12, 17, 21, 30)
        assertEquals(now.plusDays(1), nextStart(now, t(21, 30)))
        assertEquals(now.plusMinutes(30), nextStart(now, t(22)))
    }

    @Test
    fun burnInStaysSmall() {
        (0L until 200).forEach { val (x, y) = burnInStep(it); assertTrue(x in -2..2 && y in -2..2) }
        assertTrue(burnInStep(0) != burnInStep(3))
    }

    @Test
    fun helligkeit_wechseltReihum() {
        assertEquals(10, NightMode.nextBrightness(1))
        assertEquals(1, NightMode.nextBrightness(100))
        assertEquals(1, NightMode.nextBrightness(42))
    }
}

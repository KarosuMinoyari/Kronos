/* Unit-Tests zu FrameTicker. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.FrameTicker.frameIntervalMs
import de.oscar.tagesplan.global.logik.FrameTicker.nextTick
import de.oscar.tagesplan.global.logik.ShopOptions.validFps
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit-Tests zu FrameTicker; die Testnamen beschreiben den jeweiligen Fall. */
class FrameTickerTest {
    @Test
    fun intervalJeStufe_unbekanntWird30() {
        assertEquals(66L, frameIntervalMs(15))
        assertEquals(33L, frameIntervalMs(30))
        assertEquals(16L, frameIntervalMs(60))
        assertEquals(33L, frameIntervalMs(12))
        assertEquals(30, validFps(0))
    }

    @Test
    fun kleineVerspaetung_planBleibtFest() {
        // Bild kam 10 ms zu spät: der nächste Takt bleibt im festen Raster, die Rate sinkt nicht.
        assertEquals(1033L, nextTick(planned = 1000L, now = 1010L, intervalMs = 33L))
    }

    @Test
    fun haenger_keinNachholen() {
        // 500 ms Pause (z. B. Display aus): nicht 15 Bilder nachholen, sondern ab jetzt weiter.
        assertEquals(1500L, nextTick(planned = 1000L, now = 1500L, intervalMs = 33L))
    }

    @Test
    fun ueber60Sekunden_genauDieGewaehlteRate() {
        var planned = 0L
        var frames = 0
        while (planned < 60_000L) {
            val now = planned + 8 // jedes Bild wartet 8 ms auf das Display
            planned = nextTick(planned, now, frameIntervalMs(15))
            frames++
        }
        assertEquals(910, frames) // 60 000 / 66 ms, also ~15 pro Sekunde, nicht weniger
    }
}

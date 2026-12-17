/* Unit-Tests zu Radar. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.RadarMath.radarDirection
import de.oscar.tagesplan.kueche.logik.RadarMath.radarLabel
import de.oscar.tagesplan.kueche.logik.RadarMath.radarPercent
import de.oscar.tagesplan.kueche.logik.RadarMath.radarRadius
import de.oscar.tagesplan.kueche.logik.RadarMath.radarReach
import de.oscar.tagesplan.kueche.logik.RadarMath.radarStatus
import kotlin.math.abs
import kotlin.math.hypot
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Radar; die Testnamen beschreiben den jeweiligen Fall. */
class RadarTest {
    @Test fun cornersForThreeToEightAxes() {
        for (count in 3..8) {
            val p = (0 until count).map { radarDirection(it, count) }
            assertEquals(0f, p[0].first, 1e-6f)
            assertEquals(-1f, p[0].second, 1e-6f)
            assertTrue("im Uhrzeigersinn", p[1].first > 0)
            val edge = hypot(p[1].first - p[0].first, p[1].second - p[0].second)
            p.indices.forEach { i ->
                val next = p[(i + 1) % count]
                assertEquals(1f, hypot(p[i].first, p[i].second), 1e-6f)
                assertEquals(edge, hypot(next.first - p[i].first, next.second - p[i].second), 1e-5f)
            }
        }
    }

    @Test fun percentAndLimit() {
        assertEquals(0f, radarReach(-1.0), 0f)
        assertEquals(2f / 3, radarReach(1.0), 1e-6f)
        assertEquals(1f, radarReach(1.5), 0f)
        assertEquals(1f, radarReach(4.0), 0f)
        assertEquals(400, radarPercent(4.0))
    }

    @Test fun statusColors() {
        assertEquals(RadarStatus.Low, radarStatus(49))
        assertEquals(RadarStatus.Medium, radarStatus(50))
        assertEquals(RadarStatus.Medium, radarStatus(99))
        assertEquals(RadarStatus.Reached, radarStatus(100))
    }

    @Test fun labelsStayInside() {
        for (count in 3..9) {
            val r = radarRadius(300f, List(count) { 60f }, 6f, 120f)
            assertTrue(r > 0)
            (0 until count).forEach { i ->
                val x = abs(radarDirection(i, count).first)
                assertTrue(x * (r + 6f) + 60f * (1 + x) / 2 <= 150f + 1e-3f || x < 0.01f)
            }
        }
        assertEquals("Vit B12", radarLabel("Vitamin B12", true))
        assertEquals("Ballast.", radarLabel("Ballaststoffe", true))
        assertEquals("Ballaststoffe", radarLabel("Ballaststoffe", false))
    }
}

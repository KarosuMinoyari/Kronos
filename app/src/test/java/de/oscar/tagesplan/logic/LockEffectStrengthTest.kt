package de.oscar.tagesplan.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class LockEffectStrengthTest {
    @Test fun levelsDifferClearlyInAlphaDepthAndCount() {
        val (l1, l2, l3) = (1..3).map(::effectStrength)
        assertTrue(l1.alpha < l2.alpha && l2.alpha < l3.alpha)
        assertTrue(l1.depth < l2.depth && l2.depth < l3.depth)
        assertTrue(l1.count < l2.count && l2.count < l3.count)
        // Klar sichtbarer Abstand: Stufe 3 mindestens 1,5-mal so stark wie Stufe 1.
        assertTrue(l3.alpha / l1.alpha >= 1.5f && l3.depth / l1.depth >= 1.5f)
        assertTrue(effectCount(14, 1) < effectCount(14, 2) && effectCount(14, 2) < effectCount(14, 3))
        assertTrue(effectCount(3, 1) < effectCount(3, 3))
        // Außerhalb 1..3 gilt die nächste Stufe.
        assertEquals(l1, effectStrength(0))
        assertEquals(l3, effectStrength(9))
    }

    @Test fun middleStaysFreeOnAnyScreenAndRotation() {
        listOf(1080f to 2400f, 2400f to 1080f, 720f to 1600f, 38f to 56f).forEach { (w, h) ->
            (1..3).forEach { level ->
                val band = effectBand(level, w, h)
                assertTrue(band > 0f)
                assertTrue(band <= minOf(w, h) * EFFECT_MAX_DEPTH)
                // Flammen unten bleiben unter einem Drittel der Höhe, auch im Querformat.
                assertTrue(flameHeight(level, w, h) < h / 3)
            }
        }
        // Hochformat und gedreht: gleicher Randstreifen (folgt der kürzeren Seite).
        assertEquals(effectBand(2, 1080f, 2400f), effectBand(2, 2400f, 1080f), 0f)
    }

    @Test fun noiseIsSmoothDeterministicAndInRange() {
        var prev = noise1(0f, 4)
        var x = 0f
        while (x < 50f) {
            val v = noise1(x, 4)
            assertTrue(v in 0f..1f)
            assertTrue(kotlin.math.abs(v - prev) < 0.05f) // stetig: kleine Schritte, kleine Änderung
            assertEquals(v, noise1(x, 4), 0f)
            prev = v
            x += 0.01f
        }
        assertTrue(fbm(-12.3f, 1) in 0f..1f)
        // Verschiedene Saaten ergeben verschiedene Verläufe.
        assertTrue((0 until 20).any { noise1(it + 0.5f, 1) != noise1(it + 0.5f, 2) })
    }
}

/* Unit-Tests zu Bolt. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.BoltMath.BOLT_FPS
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_JOIN_ROWS
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_SLICES
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_VISIBLE_SHARE
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_WOBBLE_FPS
import de.oscar.tagesplan.global.logik.BoltMath.boltLine
import de.oscar.tagesplan.global.logik.BoltMath.boltPulses
import de.oscar.tagesplan.global.logik.BoltMath.boltThickness
import de.oscar.tagesplan.global.logik.BoltMath.boltTrail
import de.oscar.tagesplan.global.logik.BoltMath.effectFps
import de.oscar.tagesplan.global.logik.BoltMath.pulseAlpha
import de.oscar.tagesplan.global.logik.BoltMath.pulseHead
import de.oscar.tagesplan.global.logik.EffectLook.BAR_EFFECT_GAP
import de.oscar.tagesplan.global.logik.EffectLook.EFFECT_MAX_DEPTH
import de.oscar.tagesplan.global.logik.EffectLook.barInset
import de.oscar.tagesplan.global.logik.EffectLook.effectBand
import de.oscar.tagesplan.global.logik.FrameTicker.frameIntervalMs
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Blitze seit 1.29.1: Pulse gegenüber, längeres Ausklingen, Bahn am äußersten Rand, Sanduhr nicht darunter. */
class BoltTest {
    private val p = 2 * (360f + 740f)

    @Test fun atLeastTwoPulsesEvenlySpaced() {
        assertEquals(listOf(2, 3, 4), (1..3).map(::boltPulses))
        for (level in 1..3) {
            val n = boltPulses(level)
            for (t in listOf(0f, 1.3f, 7.9f)) {
                val heads = (0 until n).map { pulseHead(t, it, n, p) }.sorted()
                // Gleiche Abstände rundherum (auch über die Naht), bei zwei Pulsen genau der halbe Umfang.
                val gaps = heads.zipWithNext { a, b -> b - a } + (heads.first() + p - heads.last())
                gaps.forEach { assertEquals(p / n, it, 0.5f) }
            }
        }
        // Gleiches Tempo: beide Pulse rücken gleich weit vor.
        val d0 = pulseHead(1f, 0, 2, p) - pulseHead(0.5f, 0, 2, p)
        val d1 = pulseHead(1f, 1, 2, p) - pulseHead(0.5f, 1, 2, p)
        assertEquals(d0, d1, 0.01f)
    }

    @Test fun lightningRunsFasterOthersStay() {
        assertEquals(45, effectFps(LockEffect.Lightning, 30))
        assertEquals(45, effectFps(LockEffect.Lightning, 60))
        assertEquals(15, effectFps(LockEffect.Lightning, 15)) // „Sparsam“ bleibt
        assertEquals(30, effectFps(LockEffect.Frost, 60))
        assertEquals(22L, frameIntervalMs(BOLT_FPS))
        assertEquals(0, BOLT_FPS % BOLT_WOBBLE_FPS)
        assertTrue(BOLT_WOBBLE_FPS < BOLT_FPS && BOLT_SLICES >= 12)
        assertEquals(listOf(0, 2), BOLT_JOIN_ROWS)
    }

    @Test fun trailTwiceAsLongAndFadesToZero() {
        assertEquals(listOf(0.16f, 0.24f, 0.32f), (1..3).map(::boltTrail).map { (it * 100).toInt() / 100f })
        val trail = boltTrail(1) * p
        val head = 500f
        // Doppelt so weit hinten noch sichtbar wie vorher (alte Länge 8 %), danach ganz durchsichtig.
        assertTrue(pulseAlpha(head - 0.08f * p, head, trail, p) > 0.2f)
        assertEquals(0f, pulseAlpha(head - trail, head, trail, p), 1e-6f)
        assertEquals(0f, pulseAlpha(head - trail - 1f, head, trail, p), 0f)
    }

    @Test fun boltSticksOutOverTheEdgeInsideCappedBand() {
        for (level in 1..3) for ((w, h) in listOf(360f to 740f, 740f to 360f, 2000f to 3000f)) {
            val band = effectBand(level, w, h)
            val thick = boltThickness(level, band)
            // Nur 60–70 % der Textur im Bild, der Rest ragt über den Rand hinaus.
            val visible = (boltLine(level, band) + thick / 2) / thick
            assertEquals(BOLT_VISIBLE_SHARE, visible, 1e-4f)
            assertTrue(visible in 0.6f..0.7f)
            // Bahn bleibt im gedeckelten Randstreifen, die Mitte bleibt frei.
            assertTrue(boltLine(level, band) + thick / 2 <= band + 1e-3f)
            assertTrue(band <= minOf(w, h) * EFFECT_MAX_DEPTH + 1e-3f)
            // Sanduhr liegt innerhalb des Blitzes: Abstand vom Rand größer als die Bahn plus Lücke.
            val bar = barInset(LockEffect.Lightning, level, w, h, inset = 0f, base = 10f)
            assertTrue(bar >= boltLine(level, band) + thick / 2 + BAR_EFFECT_GAP - 1e-3f)
        }
        assertEquals(2 * (360f + 740f), p, 0f)
        // Textur rund 28 % größer als vorher.
        assertEquals(0.54f * 1.28f, boltThickness(1, 1f), 1e-4f)
    }
}

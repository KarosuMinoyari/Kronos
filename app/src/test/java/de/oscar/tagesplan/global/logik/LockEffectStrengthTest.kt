/* Unit-Tests zu LockEffectStrength. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.BoltMath.BOLT_LAP_SECONDS
import de.oscar.tagesplan.global.logik.BoltMath.boltPulses
import de.oscar.tagesplan.global.logik.BoltMath.boltTrail
import de.oscar.tagesplan.global.logik.BoltMath.pulseAlpha
import de.oscar.tagesplan.global.logik.BoltMath.pulseHead
import de.oscar.tagesplan.global.logik.EffectLook.BAR_EFFECT_GAP
import de.oscar.tagesplan.global.logik.EffectLook.EFFECT_MAX_DEPTH
import de.oscar.tagesplan.global.logik.EffectLook.EFFECT_MAX_REACH
import de.oscar.tagesplan.global.logik.EffectLook.barInset
import de.oscar.tagesplan.global.logik.EffectLook.effectAlpha
import de.oscar.tagesplan.global.logik.EffectLook.effectBand
import de.oscar.tagesplan.global.logik.EffectLook.effectCount
import de.oscar.tagesplan.global.logik.EffectLook.effectDepth
import de.oscar.tagesplan.global.logik.EffectLook.effectStrength
import de.oscar.tagesplan.global.logik.EffectLook.flameHeight
import de.oscar.tagesplan.global.logik.EffectNoise.WAVE_LENGTH_DP
import de.oscar.tagesplan.global.logik.EffectNoise.WAVE_LENGTH_OLD_DP
import de.oscar.tagesplan.global.logik.EffectNoise.fbm
import de.oscar.tagesplan.global.logik.EffectNoise.flameTongues
import de.oscar.tagesplan.global.logik.EffectNoise.loopNoise
import de.oscar.tagesplan.global.logik.EffectNoise.noise1
import de.oscar.tagesplan.global.logik.EffectNoise.waveCount
import kotlin.math.roundToInt
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu LockEffectStrength; die Testnamen beschreiben den jeweiligen Fall. */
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
                // Wellen und Flammen laufen rundherum: höchstens ein Viertel der kürzeren Seite je Rand, die Mitte bleibt frei.
                assertTrue(flameHeight(level, w, h) <= minOf(w, h) * EFFECT_MAX_REACH)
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

/** Unit-Tests zu LockEffectBorder; die Testnamen beschreiben den jeweiligen Fall. */
class LockEffectBorderTest {
    @Test fun loopNoiseClosesAroundTheCard() {
        val period = 2500f
        assertEquals(loopNoise(0f, period, 3), loopNoise(period - 0.001f, period, 3), 1e-3f)
        assertEquals(loopNoise(10f, period, 3), loopNoise(10f + period, period, 3), 1e-5f)
        var prev = loopNoise(0f, period, 3)
        var x = 0f
        while (x < period * 2) {
            val v = loopNoise(x, period, 3)
            assertTrue(v in 0f..1f)
            assertTrue(kotlin.math.abs(v - prev) < 0.05f)
            prev = v
            x += 0.01f
        }
    }

    @Test fun flameDensityGrowsWithLevel() {
        val (a, b, c) = (1..3).map { flameTongues(1080f, 60f, it) }
        assertTrue(a < b && b < c)
        assertTrue(flameTongues(10f, 60f, 1) >= 2)
    }
}

/** Unit-Tests zu LockEffectLayout; die Testnamen beschreiben den jeweiligen Fall. */
class LockEffectLayoutTest {
    private val portrait = 360f to 740f // kleiner Bildschirm in dp
    private val landscape = 740f to 360f

    @Test fun frameIsAbout30PercentDeeperButCapped() {
        assertEquals(0.117f, effectStrength(1).depth, 1e-4f)
        assertEquals(0.13f * 1.3f, effectStrength(2).depth, 1e-4f)
        assertEquals(0.17f * 1.3f, effectStrength(3).depth, 1e-4f)
        listOf(portrait, landscape, 1080f to 2400f).forEach { (w, h) ->
            LockEffect.entries.forEach { e ->
                (1..3).forEach { l -> assertTrue(effectDepth(e, l, w, h) <= minOf(w, h) * EFFECT_MAX_REACH + 1e-3f) }
            }
        }
    }

    @Test fun alphaLoweredByAThirdExceptLightning() {
        listOf(LockEffect.Frost, LockEffect.Glitch).forEach { e ->
            (1..3).forEach { l -> assertEquals(effectStrength(l).alpha * 0.67f, effectAlpha(e, l), 1e-4f) }
        }
        listOf(LockEffect.Waves, LockEffect.Flames, LockEffect.Frost, LockEffect.Glitch).forEach { e ->
            assertTrue(effectAlpha(e, 1) < effectAlpha(e, 2) && effectAlpha(e, 2) < effectAlpha(e, 3)) // Stufen steigern weiter
        }
        assertEquals(1f, effectAlpha(LockEffect.Lightning, 3), 0f)
    }

    @Test fun barMovesInsideTheEffectFrame() {
        val base = 10f
        listOf(portrait, landscape).forEach { (w, h) ->
            assertEquals(base, barInset(null, 3, w, h, 0f, base), 0f) // ohne Effekt alte Lage
            LockEffect.entries.forEach { e ->
                val (l1, l2, l3) = (1..3).map { barInset(e, it, w, h, 0f, base) }
                assertTrue(l1 <= l2 && l2 <= l3) // fester Platz je Stufe, tiefer bei höherer Stufe
                (1..3).forEach { l ->
                    val inset = barInset(e, l, w, h, 0f, base)
                    assertEquals(effectDepth(e, l, w, h) + BAR_EFFECT_GAP, inset, 1e-3f) // innerhalb, mit Abstand
                    // Leiste (15 dp) und Text (22 dp dahinter) passen noch nebeneinander, Text behält mindestens die halbe Breite.
                    assertTrue(w - (inset + 15f + 22f) - 28f >= w * 0.5f)
                }
            }
            // Sichere Fläche zählt mit: liegt die Fläche schon 24 dp eingerückt, rückt die Leiste entsprechend weniger.
            assertEquals(barInset(LockEffect.Frost, 2, w, h, 0f, base) - 24f, barInset(LockEffect.Frost, 2, w, h, 24f, base), 1e-3f)
        }
    }

    @Test fun pulseRunsAroundAndTextureIsTransparentElsewhere() {
        val p = 2000f
        val trail = boltTrail(2) * p
        // Kopf läuft zyklisch um die Karte, mehrere Pulse gleichmäßig versetzt.
        assertEquals(0f, pulseHead(0f, 0, 2, p), 1e-3f)
        assertEquals(p / 2, pulseHead(0f, 1, 2, p), 1e-3f)
        assertEquals(p / 2, pulseHead(BOLT_LAP_SECONDS / 2, 0, 1, p), 1e-2f)
        assertEquals(pulseHead(1f, 0, 1, p), pulseHead(1f + BOLT_LAP_SECONDS, 0, 1, p), 1e-2f)
        // Am Kopf schlagartig hell, davor durchsichtig, dahinter weich abklingend bis ganz durchsichtig.
        val head = 500f
        assertEquals(1f, pulseAlpha(head, head, trail, p), 0f)
        assertEquals(0f, pulseAlpha(head + 1f, head, trail, p), 0f)
        assertTrue(pulseAlpha(head - trail / 2, head, trail, p) in 0.01f..0.99f)
        assertEquals(0f, pulseAlpha(head - trail - 1f, head, trail, p), 0f)
        var prev = 1f
        var d = 0f
        while (d <= trail) { val a = pulseAlpha(head - d, head, trail, p); assertTrue(a <= prev); prev = a; d += 5f }
        // Über die Naht des Umfangs hinweg (Kopf kurz nach dem Start).
        assertTrue(pulseAlpha(p - 10f, 5f, trail, p) > 0f)
        // Stufen: mehr Pulse und längerer Puls.
        assertTrue(boltPulses(1) < boltPulses(2) && boltPulses(2) < boltPulses(3))
        assertTrue(boltTrail(1) < boltTrail(3))
    }
}

/** Unit-Tests zu WaveLength; die Testnamen beschreiben den jeweiligen Fall. */
class WaveLengthTest {
    @Test fun wavesAreTwiceAsLongAndCloseAround() {
        // 1.27.1 verdoppelt (88 dp), seit 1.30.0 nochmal 30–40 % länger.
        assertTrue(WAVE_LENGTH_DP / (2f * WAVE_LENGTH_OLD_DP) in 1.3f..1.4f)
        val perimeter = 2 * (360f + 740f)
        val doubled = (perimeter / (2f * WAVE_LENGTH_OLD_DP)).roundToInt()
        val now = waveCount(perimeter, 1f)
        assertTrue(now < doubled) // weniger Wellenberge als nach der Verdopplung
        // Ganze Zahl → nach einem Umlauf schließt sich die Kontur (Phase 2π·n), in allen Stufen gleich.
        val wavelength = perimeter / now
        assertEquals(WAVE_LENGTH_DP, wavelength, WAVE_LENGTH_DP * 0.05f)
        assertTrue(waveCount(10f, 1f) >= 4)
    }
}

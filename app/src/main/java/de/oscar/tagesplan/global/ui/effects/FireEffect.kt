/*
 * Effekt Flammen.
 */
package de.oscar.tagesplan.global.ui.effects

import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.lerp
import de.oscar.tagesplan.global.logik.EffectLook.effectCount
import de.oscar.tagesplan.global.logik.EffectNoise.flameTongues
import de.oscar.tagesplan.global.logik.EffectNoise.noise1
import de.oscar.tagesplan.global.logik.EffectStrength
import kotlin.math.PI
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Bilder je Sheet (res/drawable-nodpi, Herkunft in docs/credits.md). */
private const val FIRE_FRAMES = 5

/**
 * Flammen (Partikelfeuer): an jedem Emitter rundherum steigen Flammenwolken aus echten Feuertexturen (Kenney Particle
 * Pack, CC0) auf, drehen sich, wachsen erst und schrumpfen dann, färben sich vom hellen Kern über die Akzentfarbe zu dunkel
 * und blenden aus; additiv. Seit 1.27.0 vier Partikel je Emitter in deutlich verschiedenen Größen und kleine Funken.
 * Zufall nur je Partikel-Generation (ohne Zustand, nur aus der Zeit). Stufe: Höhe und Dichte.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param u Größe eines dp in px
 * @param height Höhe
 * @param spacing Abstand in px
 * @param s Stärke der Stufe
 * @param level Stufe (1 bis 3)
 * @param accent Akzentfarbe
 * @param sheet Bild mit mehreren Einzelbildern
 * @param dot Bild eines Lichtpunkts
 * @return Zeichenfunktion je Bildzeit
 */
internal fun fire(w: Float, h: Float, u: Float, height: Float, spacing: Float, s: EffectStrength, level: Int, accent: Color, sheet: ImageBitmap, dot: ImageBitmap): DrawScope.(Float) -> Unit {
    val hot = lerp(accent, Color.White, 0.8f)
    val dark = lerp(accent, Color.Black, 0.55f)
    val tints = List(8) { i ->
        val a = i / 7f
        ColorFilter.tint(if (a < 0.35f) lerp(hot, accent, a / 0.35f) else lerp(accent, dark, (a - 0.35f) / 0.65f), BlendMode.Modulate)
    }
    val sparkTint = ColorFilter.tint(hot, BlendMode.Modulate)
    val perParticle = 4
    /**
     * Quelle von Flammen-Partikeln.
     *
     * @property edge Kante (0 oben, 1 rechts, 2 unten, 3 links)
     * @property along Stelle entlang der Kante in px
     * @property seed Startwert, damit der Zufall wiederholbar ist
     * @property life Lebensdauer eines Teilchens
     */
    class Emitter(val edge: Int, val along: Float, val seed: Int, val life: Float)
    val rnd = Random(41)
    val emitters = (0..3).flatMap { e ->
        val len = edgeLength(e, w, h)
        val n = flameTongues(len + spacing, spacing, level)
        List(n) { i -> Emitter(e, (i + 0.5f) / n * (len + spacing) - spacing / 2, rnd.nextInt(100_000), 0.85f + rnd.nextFloat() * 0.5f) }
    }
    /**
     * Ein Funke.
     *
     * @property edge Kante (0 oben, 1 rechts, 2 unten, 3 links)
     * @property along Stelle entlang der Kante in px
     * @property life Lebensdauer eines Teilchens
     * @property phase Phasenversatz der Animation
     * @property size Größe
     */
    class Spark(val edge: Int, val along: Float, val life: Float, val phase: Float, val size: Float)
    val sparks = List(effectCount(28, level)) { val e = rnd.nextInt(4); Spark(e, rnd.nextFloat() * edgeLength(e, w, h), 0.7f + rnd.nextFloat() * 1.1f, rnd.nextFloat(), (1.5f + rnd.nextFloat() * 2f) * u) }
    return { t ->
        edgeGlow(accent.copy(alpha = (0.40f + 0.08f * noise1(t * 3f, 5)) * s.alpha), height * 0.9f, w, h, BlendMode.Plus)
        emitters.forEach { em ->
            for (k in 0 until perParticle) {
                val cycle = t / em.life + k.toFloat() / perParticle + (em.seed % 97) / 97f
                val gen = floor(cycle).toInt()
                val a = cycle - gen // Alter 0..1
                val r = Random(em.seed * 31 + k * 7 + gen * 131)
                val frame = r.nextInt(FIRE_FRAMES)
                val side = (r.nextFloat() - 0.5f) * spacing * 0.9f + sin(t * 3f + em.seed) * 5 * u * a
                // Größen von klein bis groß: kleine Zungen züngeln höher, große bleiben am Rand.
                val big = r.nextFloat()
                val size = height * (0.55f + 0.45f * sin(PI.toFloat() * min(1f, a * 1.4f))) * (0.4f + 0.95f * big)
                val inward = a * height * (0.95f - 0.25f * big) - size * 0.2f
                val spin = (r.nextFloat() - 0.5f) * 90f
                val alpha = min(1f, a / 0.12f) * (1f - a).pow(0.8f) * 0.85f * s.alpha
                val c = edgePoint(em.edge, em.along + side, inward, w, h)
                rotate(r.nextFloat() * 360f + spin * a, pivot = c) {
                    sprite(sheet, frame, FIRE_FRAMES, c, size, size, alpha, tints[(a * 7).toInt().coerceIn(0, 7)])
                }
            }
        }
        sparks.forEach { sp ->
            val p = (t / sp.life + sp.phase) % 1f
            val at = edgePoint(sp.edge, sp.along + sin(t * 2.5f + sp.phase * 9f) * 8 * u, p * height * 1.3f, w, h)
            sprite(dot, 0, 1, at, sp.size * (1.2f - 0.6f * p), sp.size * (1.2f - 0.6f * p), (1f - p) * s.alpha, sparkTint)
        }
    }
}

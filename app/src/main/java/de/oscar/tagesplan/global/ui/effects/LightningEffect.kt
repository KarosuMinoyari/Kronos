/*
 * Effekt Blitze.
 */
package de.oscar.tagesplan.global.ui.effects

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_GLOW_ALPHA
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_HEAD_GLOW_ALPHA
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_HEAD_GLOW_SCALE
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_JOIN_ROWS
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_SLICES
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_TEXTURE_SCALE
import de.oscar.tagesplan.global.logik.BoltMath.BOLT_WOBBLE_FPS
import de.oscar.tagesplan.global.logik.BoltMath.boltLine
import de.oscar.tagesplan.global.logik.BoltMath.boltPulses
import de.oscar.tagesplan.global.logik.BoltMath.boltThickness
import de.oscar.tagesplan.global.logik.BoltMath.boltTrail
import de.oscar.tagesplan.global.logik.BoltMath.pulseAlpha
import de.oscar.tagesplan.global.logik.BoltMath.pulseHead
import de.oscar.tagesplan.global.logik.EffectStrength
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.random.Random

/** Bahnen im Blitz-Sheet (fx_bolt_strip.webp: drei waagerechte Bahnen untereinander, je 512 × 128). */
private const val BOLT_ROWS = 3

/**
 * Blitze (seit 1.27.0 neu): Die Blitz-Textur (Kenney spark_05/06/07, CC0) liegt fest und nahtlos rundherum am Rand
 * (Kacheln je Kante genau eingepasst, Ecken treffen sich auf der Innenlinie), ist aber durchsichtig. Sichtbar wird sie
 * nur, wo ein Puls ([pulseHead], [pulseAlpha]) gerade drüberläuft: am Kopf schlagartig hell, dahinter weich ausklingend.
 * Die Textur selbst bewegt sich nicht; sie wackelt nur durch schnelles Wechseln zwischen 4 Varianten derselben Bahn
 * (gespiegelt/leicht versetzt, [BOLT_WOBBLE_FPS] Bilder/s). Additiv: breit in der Akzentfarbe (Leuchten) und schmal fast weiß (Kern),
 * Randschein nur am Kopf. Kacheln werden einmal berechnet; je Bild nur beleuchtete Scheiben gezeichnet.
 * Seit 1.29.1: Bahn direkt am äußersten Rand, Textur 28 % größer, mindestens zwei gegenüberliegende Pulse,
 * doppelt so langes Ausklingen, stärkeres Leuchten (Konstanten in global/logik/BoltEffect.kt).
 * Stufe: Anzahl der Pulse, Länge des Pulses, Dicke und Leuchten.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param band Breite des Randstreifens in px
 * @param s Stärke der Stufe
 * @param level Stufe (1 bis 3)
 * @param accent Akzentfarbe
 * @param strip Blitz-Textur
 * @param animate true = bewegt zeichnen
 * @return Zeichenfunktion je Bildzeit
 */
internal fun lightning(w: Float, h: Float, band: Float, s: EffectStrength, level: Int, accent: Color, strip: ImageBitmap, animate: Boolean): DrawScope.(Float) -> Unit {
    val perimeter = 2 * (w + h)
    val thick = boltThickness(level, band) // Stufe: dicker
    val line = boltLine(level, band) // direkt am äußersten Rand
    val glow = 1.5f + 0.25f * level // Stufe: breiteres Leuchten
    val rowH = strip.height / BOLT_ROWS
    val glowTint = ColorFilter.tint(accent, BlendMode.Modulate)
    val coreTint = ColorFilter.tint(lerp(accent, Color.White, 0.85f), BlendMode.Modulate)
    // Scheibe in den Koordinaten ihrer Kante: [x0]..[x1] entlang der Kante (ganze Pixel, lückenlos und ohne Überlappung,
    // sonst hellen sich die Stöße additiv auf), nach innen um die Mittellinie [line].
    /**
     * Scheibe der Blitz-Textur.
     *
     * @property x0 linker Rand in px
     * @property x1 rechter Rand in px
     * @property row Zeile
     * @property srcX Beginn im Quellbild
     * @property srcW Breite im Quellbild
     * @property arc Bogenlänge auf dem Rand
     */
    class Slice(val x0: Int, val x1: Int, val row: Int, val srcX: Int, val srcW: Int, val arc: Float)
    val rnd = Random(53)
    // Kacheln über die ganze Kantenlänge; an den Ecken schneidet die Gehrung ([miters]) sauber auf der Diagonalen, so
    // läuft die Bogenlänge ohne Sprung um die Ecke.
    val edges = (0..3).map { e ->
        val len = edgeLength(e, w, h)
        val tiles = max(1, (len / (band * 1.8f * BOLT_TEXTURE_SCALE)).roundToInt())
        val tileLen = len / tiles
        (0 until tiles).flatMap { i ->
            val row = BOLT_JOIN_ROWS[rnd.nextInt(BOLT_JOIN_ROWS.size)]
            List(BOLT_SLICES) { k ->
                val from = i * tileLen + k * tileLen / BOLT_SLICES
                val to = i * tileLen + (k + 1) * tileLen / BOLT_SLICES
                val x0 = strip.width * k / BOLT_SLICES
                Slice(from.roundToInt(), to.roundToInt(), row, x0, strip.width * (k + 1) / BOLT_SLICES - x0, edgeStart(e, w, h) + (from + to) / 2)
            }
        }
    }
    val clips = miters(w, h)
    val pulses = boltPulses(level)
    val trail = boltTrail(level) * perimeter
    val heads = FloatArray(pulses)
    return { t ->
        for (i in 0 until pulses) heads[i] = pulseHead(t, i, pulses, perimeter)
        val variant = if (animate) Math.floorMod((t * BOLT_WOBBLE_FPS).toInt(), 4) else 0
        val flip = if (variant % 2 == 1) -1f else 1f
        val shift = (if (variant >= 2) 1f else -1f) * thick * 0.05f
        // Sanfter Randschein nur direkt am Kopf.
        heads.forEach { head ->
            val (edge, along) = borderAt(head, w, h)
            val c = edgePoint(edge, along, line, w, h)
            val r = band * (1.1f + 0.3f * level) * BOLT_HEAD_GLOW_SCALE
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = BOLT_HEAD_GLOW_ALPHA * s.alpha), Color.Transparent), c, r), r, c, blendMode = BlendMode.Plus)
        }
        edges.forEachIndexed { e, slices ->
            clipPath(clips[e]) {
                // Koordinaten der Kante: x entlang der Kante, y nach innen.
                withTransform({
                    translate(if (e == 1 || e == 2) w else 0f, if (e >= 2) h else 0f)
                    rotate(e * 90f, Offset.Zero)
                    scale(1f, flip, Offset(0f, line + shift))
                }) {
                    slices.forEach { sl ->
                        var a = 0f
                        for (head in heads) a = max(a, pulseAlpha(sl.arc, head, trail, perimeter))
                        if (a < 0.004f || sl.x1 <= sl.x0) return@forEach // durchsichtig: nichts zeichnen
                        a *= s.alpha
                        val src = IntOffset(sl.srcX, sl.row * rowH)
                        val srcSize = IntSize(sl.srcW, rowH)
                        /**
                         * Zeichnet einen Durchgang der Scheibe.
                         *
                         * @param height Höhe
                         * @param alpha Deckkraft (0 bis 1)
                         * @param tint Einfärbung
                         */
                        fun pass(height: Float, alpha: Float, tint: ColorFilter) {
                            val hh = height.roundToInt().coerceAtLeast(1)
                            drawImage(strip, src, srcSize, IntOffset(sl.x0, (line + shift - hh / 2f).roundToInt()), IntSize(sl.x1 - sl.x0, hh), alpha = alpha.coerceIn(0f, 1f), colorFilter = tint, blendMode = BlendMode.Plus)
                        }
                        pass(thick * glow, BOLT_GLOW_ALPHA * a, glowTint)
                        pass(thick, a, coreTint)
                    }
                }
            }
        }
    }
}

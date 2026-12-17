/*
 * Effekt Frost.
 */
package de.oscar.tagesplan.global.ui.effects

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import de.oscar.tagesplan.global.logik.EffectLook.effectCount
import de.oscar.tagesplan.global.logik.EffectNoise.fbm
import de.oscar.tagesplan.global.logik.EffectStrength
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

/** Farbton des Eises */
private val Ice = Color(0xFFCDEEFF)

/**
 * Frost: Eisschicht am ganzen Rand aus Eistexturen in drei Größen (ambientCG Ice 002 groß, Ice 001 als wandernder Glanz,
 * Ice 003 halb so groß für feine Kristalle und Verästelungen; alle CC0, additiv), buckelige pulsierende Grenze, wandernde
 * Lichtreflexe und Glitzern in zwei Größen (viele feine, wenige größere Lichtpunkte, Kenney circle_05).
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param u Größe eines dp in px
 * @param band Breite des Randstreifens in px
 * @param s Stärke der Stufe
 * @param level Stufe (1 bis 3)
 * @param ice Eistextur
 * @param glint Textur der Lichtreflexe
 * @param fine feine Eistextur
 * @param dot Bild eines Lichtpunkts
 * @return Zeichenfunktion je Bildzeit
 */
internal fun frost(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int, ice: ImageBitmap, glint: ImageBitmap, fine: ImageBitmap, dot: ImageBitmap): DrawScope.(Float) -> Unit {
    val rnd = Random(17)
    /**
     * Buckel der Eisgrenze.
     *
     * @property edge Kante (0 oben, 1 rechts, 2 unten, 3 links)
     * @property along Stelle entlang der Kante in px
     * @property seed Startwert, damit der Zufall wiederholbar ist
     */
    class Bump(val edge: Int, val along: Float, val seed: Float)
    val spacing = 20 * u
    val bumps = (0..3).flatMap { e -> List((edgeLength(e, w, h) / spacing).toInt() + 1) { i -> Bump(e, i * spacing, rnd.nextFloat() * 40f) } }
    /**
     * Ein Glitzerpunkt.
     *
     * @property at Lage auf der Fläche
     * @property rate Tempo des Funkelns
     * @property phase Phasenversatz der Animation
     * @property size Größe
     */
    class Sparkle(val at: Offset, val rate: Float, val phase: Float, val size: Float)
    /**
     * Verteilt Glitzerpunkte am Rand.
     *
     * @param count Anzahl
     * @param small kleine Größe in px
     * @param big große Größe in px
     * @return Liste
     */
    fun sparkle(count: Int, small: Float, big: Float) = List(count) {
        val e = rnd.nextInt(4)
        Sparkle(edgePoint(e, rnd.nextFloat() * edgeLength(e, w, h), band * (0.03f + rnd.nextFloat() * 0.85f), w, h), 0.8f + rnd.nextFloat() * 2f, rnd.nextFloat() * TAU, (small + rnd.nextFloat() * (big - small)) * u)
    }
    val sparkles = sparkle(effectCount(44, level), 2f, 5f) + sparkle(effectCount(8, level), 6f, 11f)
    val iceBrush = ShaderBrush(ImageShader(ice, TileMode.Repeated, TileMode.Repeated))
    val glintBrush = ShaderBrush(ImageShader(glint, TileMode.Repeated, TileMode.Repeated))
    val fineBrush = ShaderBrush(ImageShader(fine, TileMode.Repeated, TileMode.Repeated))
    val iceTint = ColorFilter.tint(Ice, BlendMode.Modulate)
    return { t ->
        edgeGlow(Ice.copy(alpha = 0.18f * s.alpha), band * 1.1f, w, h)
        drawRect(iceBrush, size = Size(w, h), alpha = (0.75f + 0.1f * sin(t * 0.5f)) * s.alpha, colorFilter = iceTint)
        // Feine Kristalle: dritte Eistextur halb so groß gekachelt.
        withTransform({ scale(0.5f, 0.5f, Offset.Zero) }) {
            drawRect(fineBrush, size = Size(2 * w, 2 * h), alpha = 0.38f * s.alpha, colorFilter = iceTint, blendMode = BlendMode.Plus)
        }
        val dx = (t * 7 * u) % glint.width
        val dy = (t * 4 * u) % glint.height
        translate(dx, dy) {
            drawRect(glintBrush, Offset(-dx, -dy), Size(w, h), alpha = (0.28f + 0.12f * sin(t * 0.9f)) * s.alpha, colorFilter = iceTint, blendMode = BlendMode.Plus)
        }
        // Eis nur im Randstreifen: innen löschen, nach innen weich (die gemeinsame Maske blendet dann zur Mitte aus).
        val depth = band * (1f + 0.06f * sin(t * 0.7f))
        val erase = Color.Black
        if (w > 2 * depth && h > 2 * depth) drawRect(erase, Offset(depth, depth), Size(w - 2 * depth, h - 2 * depth), blendMode = BlendMode.DstOut)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, erase), depth * 0.3f, depth), Offset(depth, depth * 0.3f), Size(max(0f, w - 2 * depth), depth * 0.7f), blendMode = BlendMode.DstOut)
        drawRect(Brush.verticalGradient(listOf(erase, Color.Transparent), h - depth, h - depth * 0.3f), Offset(depth, h - depth), Size(max(0f, w - 2 * depth), depth * 0.7f), blendMode = BlendMode.DstOut)
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, erase), depth * 0.3f, depth), Offset(depth * 0.3f, depth), Size(depth * 0.7f, max(0f, h - 2 * depth)), blendMode = BlendMode.DstOut)
        drawRect(Brush.horizontalGradient(listOf(erase, Color.Transparent), w - depth, w - depth * 0.3f), Offset(w - depth, depth), Size(depth * 0.7f, max(0f, h - 2 * depth)), blendMode = BlendMode.DstOut)
        bumps.forEach { b ->
            val r = band * (0.3f + 0.45f * fbm(b.seed + t * 0.04f, 2)) * (1f + 0.08f * sin(t * 0.8f + b.seed))
            val c = edgePoint(b.edge, b.along, 0f, w, h)
            drawCircle(Brush.radialGradient(listOf(Ice.copy(alpha = 0.24f * s.alpha), Color.Transparent), c, r), r, c)
        }
        val sweep = w + h + 6 * band
        listOf(0f, 0.5f).forEach { off ->
            val c = ((t * 0.07f + off) % 1f) * sweep - 3 * band
            val shine = Brush.linearGradient(
                listOf(Color.Transparent, Color.White.copy(alpha = 0.22f * s.alpha), Color.Transparent),
                start = Offset((c - band * 1.5f) / 2, (c - band * 1.5f) / 2), end = Offset((c + band * 1.5f) / 2, (c + band * 1.5f) / 2),
            )
            drawRect(shine, size = Size(w, band))
            drawRect(shine, Offset(0f, h - band), Size(w, band))
            drawRect(shine, Offset(0f, band), Size(band, h - 2 * band))
            drawRect(shine, Offset(w - band, band), Size(band, h - 2 * band))
        }
        sparkles.forEach { g ->
            val k = max(0f, sin(t * g.rate + g.phase)).pow(8) // kurzes Aufleuchten
            if (k > 0.02f) sprite(dot, 0, 1, g.at, g.size * (0.5f + 0.5f * k), g.size * (0.5f + 0.5f * k), k * s.alpha * 1.3f, null)
        }
    }
}

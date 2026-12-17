/*
 * Effekt Glitch.
 */
package de.oscar.tagesplan.global.ui.effects

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.DrawScope
import de.oscar.tagesplan.global.logik.EffectLook.effectCount
import de.oscar.tagesplan.global.logik.EffectStrength
import kotlin.math.floor
import kotlin.random.Random

/** Roter Farbversatz */
private val GlitchRed = Color(0xFFFF3B5C)

/** Cyanfarbener Farbversatz */
private val GlitchCyan = Color(0xFF22D3EE)

/**
 * Glitch: ruhige Bildzeilen am Rand plus wiederkehrende Störungen (je Stufe öfter und länger) mit Farbversatz rot/cyan,
 * verschobenen Zeilen und Randversatz; seit 1.27.0 zusätzlich viele kleine Störstreifen und kurze Mini-Störungen
 * zwischen den großen. Nur im oberen und unteren Teil und an den Seiten, die Mitte bleibt ruhig.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param u Größe eines dp in px
 * @param band Breite des Randstreifens in px
 * @param s Stärke der Stufe
 * @param level Stufe (1 bis 3)
 * @param animate true = bewegt zeichnen
 * @return Zeichenfunktion je Bildzeit
 */
internal fun glitch(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int, animate: Boolean): DrawScope.(Float) -> Unit {
    val period = 2.6f - 0.4f * (level - 1)
    val burst = 0.35f + 0.1f * (level - 1)
    val bars = effectCount(5, level)
    val small = effectCount(14, level)
    val lineGap = 3 * u
    val scan = Color.White.copy(alpha = 0.06f * s.alpha)
    val zone = h * 0.24f
    /**
     * Viele kleine Störstreifen.
     *
     * @param r Zufallsgenerator
     * @param count Anzahl
     * @param a Deckkraft
     */
    fun DrawScope.tinyStripes(r: Random, count: Int, a: Float) = repeat(count) {
        val side = r.nextInt(3) // oben, unten, Seite
        val sw = (8 + r.nextFloat() * 60) * u
        val sh = (1 + r.nextFloat() * 2.5f) * u
        val (x, y) = when (side) {
            0 -> r.nextFloat() * w to r.nextFloat() * zone
            1 -> r.nextFloat() * w to h - r.nextFloat() * zone
            else -> (if (r.nextBoolean()) r.nextFloat() * band else w - r.nextFloat() * band - sw) to r.nextFloat() * h
        }
        val c = when (r.nextInt(3)) { 0 -> GlitchRed; 1 -> GlitchCyan; else -> Color.White }
        drawRect(c.copy(alpha = 0.5f * a), Offset(x, y), Size(sw, sh))
    }
    return { tAnim ->
        val t = if (animate) tAnim else burst / 2 // Standbild mitten in einer Störung
        var y = 0f
        while (y < band * 1.4f) {
            drawLine(scan, Offset(0f, y), Offset(w, y), u * 0.8f)
            drawLine(scan, Offset(0f, h - y), Offset(w, h - y), u * 0.8f)
            y += lineGap
        }
        val n = floor(t / period)
        val phase = t - n * period
        if (phase <= burst) {
            val r = Random(n.toInt() * 31 + (phase / 0.06f).toInt()) // wechselt alle 60 ms
            val a = s.alpha * (0.7f + 0.3f * r.nextFloat())
            drawRect(GlitchRed.copy(alpha = 0.28f * a), Offset(0f, 0f), Size(band * 0.25f, h))
            drawRect(GlitchCyan.copy(alpha = 0.28f * a), Offset(w - band * 0.25f, 0f), Size(band * 0.25f, h))
            repeat(bars) {
                val top = r.nextBoolean()
                val yy = if (top) r.nextFloat() * zone else h - zone + r.nextFloat() * zone
                val sh = (3 + r.nextFloat() * 12) * u
                val x = r.nextFloat() * w * 0.5f - w * 0.1f
                val sw = w * (0.3f + r.nextFloat() * 0.6f)
                val shift = (5 + r.nextFloat() * 14) * u
                drawRect(GlitchRed.copy(alpha = 0.45f * a), Offset(x - shift, yy), Size(sw, sh))
                drawRect(GlitchCyan.copy(alpha = 0.45f * a), Offset(x + shift, yy + sh * 0.35f), Size(sw, sh))
                drawRect(Color.White.copy(alpha = 0.18f * a), Offset(x + shift * 0.3f, yy + sh * 0.2f), Size(sw * 0.7f, sh * 0.35f))
            }
            repeat(bars / 2 + 1) {
                val left = r.nextBoolean()
                val x = if (left) r.nextFloat() * band else w - r.nextFloat() * band
                val yy = r.nextFloat() * h
                drawRect((if (left) GlitchCyan else GlitchRed).copy(alpha = 0.4f * a), Offset(x, yy), Size((2 + r.nextFloat() * 5) * u, h * (0.05f + r.nextFloat() * 0.12f)))
            }
            tinyStripes(r, small, a)
        } else {
            // Mini-Störung: etwa alle 0,7 s für 80 ms ein paar feine Streifen.
            val m = floor(t / 0.7f)
            if (t - m * 0.7f < 0.08f) tinyStripes(Random(m.toInt() * 17 + 5), 2 + level, s.alpha * 0.7f)
        }
    }
}

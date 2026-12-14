package de.oscar.tagesplan.ui

import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import de.oscar.tagesplan.logic.EFFECT_MAX_LEVEL
import de.oscar.tagesplan.logic.LockEffect
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

private const val FX_CYCLE_MS = 3_600_000L
private const val FX_MAX_FPS = 30 // dezente Bewegung braucht nicht mehr, spart Akku

private val Fire = Color(0xFFFF7A2E)
private val Ember = Color(0xFFFFC14D)
private val Ice = Color(0xFFBFE9FF)
private val Bolt = Color(0xFFD9E8FF)
private val GlitchRed = Color(0xFFFF3B5C)
private val GlitchCyan = Color(0xFF22D3EE)

/**
 * Dezenter Effekt auf der Sperrbildschirm-Karte, nur an den Rändern und immer hinter dem Inhalt (Text bleibt frei).
 * Bewegt sich nur, solange [animate] (Karte sichtbar und Bewegung an); bei ausgeschaltetem Display ist die Karte
 * gestoppt, dann wird nichts gezeichnet oder animiert. [level] 1..3 = Intensität (Upgrade).
 */
@Composable
fun Modifier.lockEffect(effect: LockEffect?, level: Int, animate: Boolean, fps: Int): Modifier {
    if (effect == null) return this
    var time by remember { mutableFloatStateOf(2.05f) } // Standbild für Flammen und Frost
    LaunchedEffect(animate, fps, effect) {
        if (animate) ticker(minOf(fps, FX_MAX_FPS)) { now -> time = (now % FX_CYCLE_MS) / 1000f; true }
    }
    val k = 0.6f + 0.4f * (level.coerceIn(1, EFFECT_MAX_LEVEL) - 1) // 0,6 · 1,0 · 1,4
    return drawWithCache {
        val u = density
        val w = size.width
        val h = size.height
        val rnd = Random(11)
        when (effect) {
            LockEffect.Flames -> {
                class Tongue(val x: Float, val width: Float, val phase: Float, val speed: Float)
                val tongues = List(16) { i -> Tongue((i + rnd.nextFloat()) / 16f * w, (26 + rnd.nextFloat() * 30) * u, rnd.nextFloat() * 6.28f, 1.6f + rnd.nextFloat() * 1.6f) }
                val glow = Brush.verticalGradient(0f to Color.Transparent, 1f to Fire.copy(alpha = 0.16f * k), startY = h - 90 * u * k, endY = h)
                onDrawBehind {
                    drawRect(glow, topLeft = Offset(0f, h - 90 * u * k), size = Size(w, 90 * u * k))
                    tongues.forEach { t ->
                        val flicker = 0.65f + 0.25f * sin(time * t.speed + t.phase) + 0.1f * sin(time * 5.3f + t.phase * 2)
                        val height = h * 0.085f * k * flicker
                        val sway = sin(time * 1.3f + t.phase) * 6 * u
                        val path = Path().apply {
                            moveTo(t.x - t.width / 2, h)
                            quadraticTo(t.x - t.width / 3 + sway / 2, h - height * 0.55f, t.x + sway, h - height)
                            quadraticTo(t.x + t.width / 3 + sway / 2, h - height * 0.55f, t.x + t.width / 2, h)
                            close()
                        }
                        drawPath(path, Brush.verticalGradient(0f to Color.Transparent, 0.5f to Fire.copy(alpha = 0.14f * k), 1f to Ember.copy(alpha = 0.22f * k), startY = h - height, endY = h))
                    }
                }
            }
            LockEffect.Frost -> {
                val edge = 28 * u * k
                // Eiskristalle: verzweigte Linien aus den vier Ecken, feste Saat.
                val crystals = List(4) { corner ->
                    val ox = if (corner % 2 == 0) 0f else w
                    val oy = if (corner < 2) 0f else h
                    val dirX = if (corner % 2 == 0) 1f else -1f
                    val dirY = if (corner < 2) 1f else -1f
                    List(5) {
                        val a = (0.15f + rnd.nextFloat() * 0.7f) * (PI.toFloat() / 2)
                        val len = (50 + rnd.nextFloat() * 70) * u * k
                        val start = Offset(ox, oy)
                        val end = Offset(ox + dirX * cos(a) * len, oy + dirY * sin(a) * len)
                        val mid = Offset((start.x + end.x) / 2, (start.y + end.y) / 2)
                        val side = Offset(mid.x + dirX * cos(a + 0.6f) * len * 0.3f, mid.y + dirY * sin(a + 0.6f) * len * 0.3f)
                        Triple(Pair(start, end), Pair(mid, side), rnd.nextFloat() * 6.28f)
                    }
                }.flatten()
                val ice = Ice.copy(alpha = 0.13f * k)
                onDrawBehind {
                    drawRect(Brush.verticalGradient(listOf(ice, Color.Transparent), startY = 0f, endY = edge), size = Size(w, edge))
                    drawRect(Brush.verticalGradient(listOf(Color.Transparent, ice), startY = h - edge, endY = h), topLeft = Offset(0f, h - edge), size = Size(w, edge))
                    drawRect(Brush.horizontalGradient(listOf(ice, Color.Transparent), startX = 0f, endX = edge), size = Size(edge, h))
                    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, ice), startX = w - edge, endX = w), topLeft = Offset(w - edge, 0f), size = Size(edge, h))
                    crystals.forEach { (main, branch, phase) ->
                        val shimmer = 0.7f + 0.3f * sin(time * 0.7f + phase)
                        val c = Ice.copy(alpha = 0.22f * k * shimmer)
                        drawLine(c, main.first, main.second, strokeWidth = max(1f, u), cap = StrokeCap.Round)
                        drawLine(c, branch.first, branch.second, strokeWidth = max(1f, 0.8f * u), cap = StrokeCap.Round)
                    }
                }
            }
            LockEffect.Lightning -> {
                val period = 6f / (0.7f + 0.3f * k) // stärkere Stufe: etwas öfter
                val flash = 0.22f
                onDrawBehind {
                    val tt = if (animate) time else 0.05f // Standbild (Vorschau, Bewegung aus): mitten im Aufblitzen
                    val n = floor(tt / period)
                    val phase = tt - n * period
                    if (phase > flash) return@onDrawBehind
                    val fade = 1f - phase / flash
                    val r = Random(n.toInt())
                    val left = r.nextBoolean()
                    val x0 = if (left) (8 + r.nextFloat() * 20) * u else w - (8 + r.nextFloat() * 20) * u
                    val y0 = h * (0.05f + r.nextFloat() * 0.3f)
                    val y1 = y0 + h * (0.25f + r.nextFloat() * 0.2f) * k
                    val path = Path().apply {
                        moveTo(x0, y0)
                        val steps = 9
                        for (i in 1..steps) {
                            val y = y0 + (y1 - y0) * i / steps
                            val jitter = (r.nextFloat() - 0.5f) * 26 * u
                            lineTo((x0 + jitter).coerceIn(2 * u, w - 2 * u), y)
                        }
                    }
                    val edgeGlow = Bolt.copy(alpha = 0.10f * k * fade)
                    drawRect(
                        Brush.horizontalGradient(if (left) listOf(edgeGlow, Color.Transparent) else listOf(Color.Transparent, edgeGlow), startX = if (left) 0f else w - 60 * u, endX = if (left) 60 * u else w),
                        topLeft = Offset(if (left) 0f else w - 60 * u, 0f), size = Size(60 * u, h),
                    )
                    drawPath(path, Bolt.copy(alpha = 0.16f * k * fade), style = Stroke(width = 6 * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                    drawPath(path, Bolt.copy(alpha = 0.55f * k * fade), style = Stroke(width = 1.4f * u, cap = StrokeCap.Round, join = StrokeJoin.Round))
                }
            }
            LockEffect.Glitch -> {
                val period = 3.4f
                val burst = 0.28f
                onDrawBehind {
                    val tt = if (animate) time else 0.05f // Standbild (Vorschau, Bewegung aus): mitten im Aufblitzen
                    val n = floor(tt / period)
                    val phase = tt - n * period
                    if (phase > burst) return@onDrawBehind
                    val r = Random(n.toInt() * 31 + (phase * 20).toInt()) // wechselt mehrmals pro Störung
                    repeat((3 + 2 * k).toInt()) {
                        // Streifen nur im oberen und unteren Viertel, damit die Mitte (Blockname, Restzeit) ruhig bleibt.
                        val band = if (r.nextBoolean()) r.nextFloat() * 0.25f else 0.75f + r.nextFloat() * 0.25f
                        val y = h * band
                        val sh = (2 + r.nextFloat() * 7) * u
                        val x = r.nextFloat() * w * 0.6f
                        val sw = w * (0.2f + r.nextFloat() * 0.4f)
                        val shift = (4 + r.nextFloat() * 8) * u
                        drawRect(GlitchRed.copy(alpha = 0.16f * k), Offset(x - shift, y), Size(sw, sh))
                        drawRect(GlitchCyan.copy(alpha = 0.16f * k), Offset(x + shift, y + sh * 0.4f), Size(sw, sh))
                    }
                }
            }
        }
    }
}

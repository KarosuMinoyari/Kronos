package de.oscar.tagesplan.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.lerp
import kotlinx.coroutines.delay
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin

private const val MOTION_PERIOD_MS = 6000L
private const val MOTION_FRAME_MS = 83L // ~12 Bilder pro Sekunde: ruhig und sparsam

/** Rahmen mit Bewegung (Pulsieren bzw. umlaufender Glanz). */
private val MovingFrames = setOf("frame_segment", "frame_prism")

/**
 * Kartenrahmen als Modifier: zeichnet die Form [frameId] hinter den Inhalt, Akzent [color].
 * Animiert nur, solange [motion] true ist (Karte sichtbar und in den Optionen erlaubt), mit niedriger Bildrate.
 * [scale] verkleinert Linien und Abstände für Vorschauen.
 */
@Composable
fun Modifier.cardFrame(frameId: String, color: Color, motion: Boolean, scale: Float = 1f): Modifier {
    var phase by remember { mutableFloatStateOf(0.15f) }
    val animate = motion && frameId in MovingFrames
    LaunchedEffect(animate) {
        while (animate) {
            phase = (SystemClock.uptimeMillis() % MOTION_PERIOD_MS) / MOTION_PERIOD_MS.toFloat()
            delay(MOTION_FRAME_MS)
        }
    }
    // Pfade werden nur bei Größenwechsel neu gebaut; phase wird erst beim Zeichnen gelesen (kein Neuaufbau).
    return drawWithCache {
        val u = density * scale
        fun w(dp: Float) = max(1f, dp * u)
        val outer = Rect(Offset.Zero, size).deflate(w(3f))
        val inner = outer.deflate(w(3.5f))

        when (frameId) {
            "frame_bevel" -> {
                val p = chamfer(outer, 16 * u)
                onDrawBehind { drawPath(p, color.copy(alpha = 0.85f), style = Stroke(w(1.5f))) }
            }
            "frame_bracket" -> {
                val b = brackets(outer, 28 * u)
                onDrawBehind {
                    drawRect(color.copy(alpha = 0.22f), outer.topLeft, outer.size, style = Stroke(w(1f)))
                    drawPath(b, color, style = Stroke(w(2.5f), cap = StrokeCap.Square))
                }
            }
            "frame_double" -> {
                val o = chamfer(outer, 18 * u)
                val i = chamfer(inner, 15 * u)
                onDrawBehind {
                    glow(o, color, w(1.5f), 1f)
                    drawPath(o, color, style = Stroke(w(1.5f)))
                    drawPath(i, color.copy(alpha = 0.4f), style = Stroke(w(1f)))
                }
            }
            "frame_segment" -> {
                val o = chamfer(outer, 18 * u)
                val b = brackets(outer, 30 * u, cut = 18 * u)
                val dashes = PathEffect.dashPathEffect(floatArrayOf(22 * u, 6 * u))
                onDrawBehind {
                    val pulse = 0.55f + 0.45f * sin(phase * 2 * PI.toFloat()) // sanftes Atmen, 6 s je Zyklus
                    glow(o, color, w(2f), pulse)
                    drawPath(o, color.copy(alpha = 0.7f), style = Stroke(w(1.5f), pathEffect = dashes))
                    drawPath(b, color, style = Stroke(w(3f)))
                }
            }
            "frame_prism" -> {
                val o = chamfer(outer, 20 * u)
                val i = chamfer(inner, 17 * u)
                val b = brackets(outer, 34 * u, cut = 20 * u)
                val measure = PathMeasure().apply { setPath(o, true) }
                val bright = lerp(color, Color.White, 0.55f)
                onDrawBehind {
                    glow(o, color, w(1.5f), 0.8f)
                    drawPath(o, color.copy(alpha = 0.8f), style = Stroke(w(1.5f)))
                    drawPath(i, color.copy(alpha = 0.3f), style = Stroke(w(1f)))
                    drawPath(b, color, style = Stroke(w(3f)))
                    // Glanz: Kopf hell, Schweif blasser, läuft einmal pro Zyklus um.
                    val head = phase * measure.length
                    listOf(0.18f to 0.22f, 0.09f to 0.45f, 0.035f to 1f).forEach { (len, a) ->
                        val seg = segment(measure, head - len * measure.length, head)
                        glow(seg, bright, w(2f), a)
                        drawPath(seg, bright.copy(alpha = a), style = Stroke(w(2f), cap = StrokeCap.Round))
                    }
                }
            }
            else -> onDrawBehind { // frame_line, gratis
                drawRect(color.copy(alpha = 0.55f), outer.topLeft, outer.size, style = Stroke(w(1f)))
            }
        }
    }
}

/** Rechteck mit abgeschrägten Ecken (Fase [c]). */
private fun chamfer(r: Rect, c: Float) = Path().apply {
    moveTo(r.left + c, r.top); lineTo(r.right - c, r.top); lineTo(r.right, r.top + c)
    lineTo(r.right, r.bottom - c); lineTo(r.right - c, r.bottom); lineTo(r.left + c, r.bottom)
    lineTo(r.left, r.bottom - c); lineTo(r.left, r.top + c); close()
}

/** Vier Eckwinkel der Schenkellänge [len]; mit [cut] folgen sie einer abgeschrägten Ecke. */
private fun brackets(r: Rect, len: Float, cut: Float = 0f) = Path().apply {
    val corners = listOf(
        Triple(r.topLeft, 1f, 1f), Triple(r.topRight, -1f, 1f),
        Triple(r.bottomRight, -1f, -1f), Triple(r.bottomLeft, 1f, -1f),
    )
    corners.forEach { (c, dx, dy) ->
        moveTo(c.x, c.y + dy * (cut + len))
        lineTo(c.x, c.y + dy * cut)
        lineTo(c.x + dx * cut, c.y)
        lineTo(c.x + dx * (cut + len), c.y)
    }
}

/** Teilstück der geschlossenen Kontur von [from] bis [to]; über den Startpunkt hinweg zusammengesetzt. */
private fun segment(m: PathMeasure, from: Float, to: Float) = Path().apply {
    val len = m.length
    if (from >= 0f) {
        m.getSegment(from, to, this, true)
    } else {
        m.getSegment(len + from, len, this, true)
        m.getSegment(0f, to, this, true)
    }
}

/** Weicher Schein ohne Unschärfe-Filter: zwei breite, sehr blasse Striche unter der Linie. */
private fun DrawScope.glow(path: Path, color: Color, width: Float, strength: Float) {
    drawPath(path, color.copy(alpha = 0.07f * strength), style = Stroke(width * 8))
    drawPath(path, color.copy(alpha = 0.14f * strength), style = Stroke(width * 3.5f))
}

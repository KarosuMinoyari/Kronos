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
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.lerp
import de.oscar.tagesplan.data.DefaultBackgroundId
import de.oscar.tagesplan.ui.theme.BlockColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.sin
import kotlin.random.Random

private const val CYCLE_MS = 3_600_000L // Zeit läuft in einer Stunde einmal um; alle Bewegungen sind darin stetig genug
private const val MAX_FPS = 30 // langsames Rieseln braucht nicht mehr

/**
 * Sehr gedimmter Hintergrund für Heute und Sperrbildschirm-Karte, Stil [styleId] (null = aus) in Farbe [color].
 * Bewegt sich nur, solange [animate] (sichtbar und Bewegung erlaubt), mit höchstens 30 Bildern pro Sekunde.
 * Alles bleibt unter ca. 25 % Deckkraft und hinter dem Inhalt, damit Text und Rahmen klar lesbar bleiben.
 */
@Composable
fun Modifier.backdrop(styleId: String?, color: Color, animate: Boolean, fps: Int, scale: Float = 1f): Modifier {
    if (styleId == null) return this
    var time by remember { mutableFloatStateOf(37f) } // Standbild für Vorschauen und „Bewegung aus“
    val moving = animate && styleId != DefaultBackgroundId
    LaunchedEffect(moving, fps) {
        if (moving) ticker(minOf(fps, MAX_FPS)) { now -> time = (now % CYCLE_MS) / 1000f; true }
    }
    return drawWithCache {
        val u = density * scale
        val w = size.width
        val h = size.height
        val rnd = Random(7) // feste Saat: gleiches Muster bei jedem Aufbau
        val tau = 2 * PI.toFloat()
        val glow = Brush.verticalGradient(0f to color.copy(alpha = 0.10f), 0.55f to Color.Transparent, startY = 0f, endY = h)

        when (styleId) {
            "bg_rain" -> {
                class Drop(val x: Float, val y0: Float, val len: Float, val speed: Float, val alpha: Float)
                val drops = List(36) {
                    Drop(rnd.nextFloat() * w, rnd.nextFloat(), (40 + rnd.nextFloat() * 90) * u, (14 + rnd.nextFloat() * 22) * u, 0.05f + rnd.nextFloat() * 0.08f)
                }
                onDrawBehind {
                    drawRect(glow)
                    drops.forEach { d ->
                        val span = h + d.len
                        val y = (d.y0 * span + d.speed * time) % span - d.len
                        drawLine(
                            Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = d.alpha)), startY = y, endY = y + d.len),
                            Offset(d.x, y), Offset(d.x, y + d.len), strokeWidth = max(1f, u),
                        )
                    }
                }
            }
            "bg_particles" -> {
                class Mote(val x: Float, val y0: Float, val speed: Float, val r: Float, val phase: Float, val alpha: Float)
                val motes = List(48) {
                    Mote(rnd.nextFloat() * w, rnd.nextFloat(), (5 + rnd.nextFloat() * 9) * u, (0.8f + rnd.nextFloat() * 1.2f) * u, rnd.nextFloat() * tau, 0.10f + rnd.nextFloat() * 0.15f)
                }
                onDrawBehind {
                    drawRect(glow)
                    motes.forEach { m ->
                        val span = h + 8 * u
                        val y = (m.y0 * span + m.speed * time) % span - 4 * u
                        val x = m.x + sin(time * 0.3f + m.phase) * 6 * u
                        val twinkle = 0.6f + 0.4f * sin(time * 0.8f + m.phase)
                        drawCircle(color.copy(alpha = m.alpha * twinkle), max(0.7f, m.r), Offset(x, y))
                    }
                }
            }
            "bg_grid" -> {
                val step = 26 * u
                val rows = (0..(h / step).toInt()).map { r ->
                    r * step + step / 2 to (0..(w / step).toInt()).map { c -> Offset(c * step + step / 2, r * step + step / 2) }
                }
                val band = h * 0.22f
                onDrawBehind {
                    drawRect(glow)
                    // Heller Streifen wandert in 24 s von oben nach unten durch das Raster.
                    val center = (time % 24f) / 24f * (h + 2 * band) - band
                    rows.forEach { (y, points) ->
                        val k = (1f - abs(y - center) / band).coerceAtLeast(0f)
                        drawPoints(points, PointMode.Points, color.copy(alpha = 0.05f + 0.15f * k), strokeWidth = max(1.5f, 2 * u), cap = StrokeCap.Round)
                    }
                }
            }
            "bg_aurora" -> {
                val tints = listOf(color, lerp(color, BlockColors.Violet, 0.5f), lerp(color, Color.White, 0.3f))
                onDrawBehind {
                    tints.forEachIndexed { i, tint ->
                        val period = 40f + 12f * i // sehr langsam, jede Bahn eigenes Tempo
                        val cx = w * (0.5f + 0.35f * sin(time / period * tau + i * 2f))
                        val cy = h * (0.14f + 0.2f * i)
                        drawRect(
                            Brush.radialGradient(
                                listOf(tint.copy(alpha = if (i == 2) 0.06f else 0.10f), Color.Transparent),
                                center = Offset(cx, cy),
                                radius = w * 0.9f,
                            ),
                        )
                    }
                }
            }
            else -> onDrawBehind { drawRect(glow) } // bg_plain: ruhiger Verlauf, ohne Bewegung
        }
    }
}

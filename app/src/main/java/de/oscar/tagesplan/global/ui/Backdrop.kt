/*
 * Gezeichnete Hintergründe.
 */
package de.oscar.tagesplan.global.ui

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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import de.oscar.tagesplan.global.daten.DefaultBackgroundId
import de.oscar.tagesplan.global.logik.BackdropLayer
import de.oscar.tagesplan.global.logik.Backdrops.BG_AURORA_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_GLOW_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_GRID_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_GRID_BAND_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_PARTICLE_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_RAIN_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.backdropAlpha
import de.oscar.tagesplan.global.logik.Backdrops.backdropLayers
import de.oscar.tagesplan.global.logik.Backdrops.backdropStrength
import de.oscar.tagesplan.global.ui.theme.BlockColors
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.max
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val CYCLE_MS = 3_600_000L // Zeit läuft in einer Stunde einmal um; alle Bewegungen sind darin stetig genug

private const val MAX_FPS = 30 // langsames Rieseln braucht nicht mehr

/** Voller Kreis im Bogenmaß */
private const val TAU = 2 * PI.toFloat()

/**
 * Gedimmter Hintergrund für Heute und Sperrbildschirm-Karte, Stil [styleId] (null = aus) in Farbe [color].
 * Bewegt sich nur, solange [animate] (sichtbar und Bewegung erlaubt), mit höchstens 30 Bildern pro Sekunde; sonst Standbild.
 * Seit 1.31.0 deutlich sichtbarer (vorher 5–25 % Deckkraft und 1–2 dp kleine Teilchen: auf dem fast schwarzen Grund
 * kaum zu sehen) und mit Stufe [level] aus der Streak: mehr und größere Teilchen, mehr Deckkraft, eine Schicht mehr
 * je Stufe (Werte in global/logik/Backdrops.kt, Deckkraft gedeckelt, damit Text lesbar bleibt).
 *
 * @param styleId Shop-ID des Hintergrunds
 * @param color Farbe
 * @param animate true = bewegt zeichnen
 * @param fps Bilder pro Sekunde
 * @param scale Vergrößerungsfaktor der Linien
 * @param level Stufe (1 bis 3)
 * @return Modifier mit Hintergrund
 */
@Composable
fun Modifier.backdrop(styleId: String?, color: Color, animate: Boolean, fps: Int, scale: Float = 1f, level: Int = 1): Modifier {
    if (styleId == null) return this
    var time by remember { mutableFloatStateOf(37f) } // Standbild für Vorschauen und „Bewegung aus“
    val moving = animate && styleId != DefaultBackgroundId
    LaunchedEffect(moving, fps) {
        if (moving) ticker(minOf(fps, MAX_FPS)) { now -> time = (now % CYCLE_MS) / 1000f; true }
        else time = 37f
    }
    return drawWithCache {
        val u = density * scale
        val w = size.width
        val h = size.height
        val strength = backdropStrength(level)
        val layers = backdropLayers(level)
        val glow = Brush.verticalGradient(0f to color.copy(alpha = backdropAlpha(BG_GLOW_ALPHA, level, layers[0])), 0.55f to Color.Transparent, startY = 0f, endY = h)
        // Jede Schicht einmal aufgebaut (Teilchen, Raster), je Bild nur gezeichnet.
        val draws: List<DrawScope.(Float) -> Unit> = layers.mapIndexed { i, l ->
            val n = { base: Int -> max(1, (base * strength.count * l.count).roundToInt()) }
            val sz = strength.size * l.size
            when (styleId) {
                "bg_rain" -> rain(w, h, u, color, level, l, n(36), sz)
                "bg_particles" -> particles(w, h, u, color, level, l, n(48), sz)
                "bg_grid" -> grid(w, h, u, color, level, l, i, sz)
                "bg_aurora" -> aurora(w, h, color, level, l, i)
                else -> plain(w, h, color, level, l, i)
            }
        }
        onDrawBehind {
            // Auf die eigene Fläche zuschneiden: Tropfen, Höfe und Verläufe ragen sonst aus den Vorschau-Feldern heraus.
            clipRect {
                drawRect(glow)
                draws.forEach { it(this, time) }
            }
        }
    }
}

/**
 * Regen: kräftige Tropfen (heller Kopf) mit Schliere (breiter, zarter Streifen dahinter).
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param u Größe eines dp in px
 * @param color Farbe
 * @param level Stufe (1 bis 3)
 * @param l Schicht
 * @param count Anzahl
 * @param sz Größenfaktor
 * @return Zeichenfunktion je Bildzeit
 */
private fun rain(w: Float, h: Float, u: Float, color: Color, level: Int, l: BackdropLayer, count: Int, sz: Float): DrawScope.(Float) -> Unit {
    val rnd = Random(l.seed)
    /**
     * Ein Regentropfen.
     *
     * @property x Stelle im Muster bzw. x-Koordinate
     * @property y0 y-Startwert
     * @property len Länge
     * @property speed Tempo
     * @property alpha Deckkraft (0 bis 1)
     * @property width Breite
     */
    class Drop(val x: Float, val y0: Float, val len: Float, val speed: Float, val alpha: Float, val width: Float)
    val base = backdropAlpha(BG_RAIN_ALPHA, level, l)
    val drops = List(count) {
        Drop(rnd.nextFloat() * w, rnd.nextFloat(), (50 + rnd.nextFloat() * 110) * u * sz, (16 + rnd.nextFloat() * 26) * u * l.speed, base * (0.55f + rnd.nextFloat() * 0.45f), (1.2f + rnd.nextFloat() * 1.2f) * u * sz)
    }
    val head = lerp(color, Color.White, 0.45f)
    return { t ->
        drops.forEach { d ->
            val span = h + d.len
            val y = (d.y0 * span + d.speed * t) % span - d.len
            drawLine(
                Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = d.alpha * 0.35f)), startY = y - d.len * 0.4f, endY = y + d.len),
                Offset(d.x, y - d.len * 0.4f), Offset(d.x, y + d.len), strokeWidth = d.width * 3.5f, cap = StrokeCap.Round,
            )
            drawLine(
                Brush.verticalGradient(listOf(Color.Transparent, color.copy(alpha = d.alpha)), startY = y, endY = y + d.len),
                Offset(d.x, y), Offset(d.x, y + d.len), strokeWidth = max(1f, d.width), cap = StrokeCap.Round,
            )
            drawCircle(head.copy(alpha = (d.alpha * 1.5f).coerceAtMost(1f)), d.width * 1.1f, Offset(d.x, y + d.len))
        }
    }
}

/**
 * Partikel: sinken, schwanken, funkeln; mit weichem Hof, damit sie auf dem dunklen Grund sichtbar sind.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param u Größe eines dp in px
 * @param color Farbe
 * @param level Stufe (1 bis 3)
 * @param l Schicht
 * @param count Anzahl
 * @param sz Größenfaktor
 * @return Zeichenfunktion je Bildzeit
 */
private fun particles(w: Float, h: Float, u: Float, color: Color, level: Int, l: BackdropLayer, count: Int, sz: Float): DrawScope.(Float) -> Unit {
    val rnd = Random(l.seed)
    /**
     * Ein Partikel.
     *
     * @property x Stelle im Muster bzw. x-Koordinate
     * @property y0 y-Startwert
     * @property speed Tempo
     * @property r Radius
     * @property phase Phasenversatz der Animation
     * @property alpha Deckkraft (0 bis 1)
     */
    class Mote(val x: Float, val y0: Float, val speed: Float, val r: Float, val phase: Float, val alpha: Float)
    val base = backdropAlpha(BG_PARTICLE_ALPHA, level, l)
    val motes = List(count) {
        Mote(rnd.nextFloat() * w, rnd.nextFloat(), (5 + rnd.nextFloat() * 9) * u * l.speed, (1.4f + rnd.nextFloat() * 2f) * u * sz, rnd.nextFloat() * TAU, base * (0.5f + rnd.nextFloat() * 0.5f))
    }
    val light = lerp(color, Color.White, 0.35f)
    return { t ->
        motes.forEach { m ->
            val span = h + 16 * u
            val y = (m.y0 * span + m.speed * t) % span - 8 * u
            val x = m.x + sin(t * 0.3f * l.speed + m.phase) * 6 * u
            val twinkle = 0.55f + 0.45f * sin(t * 0.8f + m.phase)
            val c = Offset(x, y)
            drawCircle(Brush.radialGradient(listOf(color.copy(alpha = m.alpha * twinkle * 0.45f), Color.Transparent), c, m.r * 4f), m.r * 4f, c)
            drawCircle(light.copy(alpha = m.alpha * twinkle), max(0.8f, m.r), c)
        }
    }
}

/**
 * Raster: Punkte, ein heller Streifen wandert durch; weitere Schichten feiner und versetzt mit eigenem Tempo.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param u Größe eines dp in px
 * @param color Farbe
 * @param level Stufe (1 bis 3)
 * @param l Schicht
 * @param index laufende Nummer (ab 0)
 * @param sz Größenfaktor
 * @return Zeichenfunktion je Bildzeit
 */
private fun grid(w: Float, h: Float, u: Float, color: Color, level: Int, l: BackdropLayer, index: Int, sz: Float): DrawScope.(Float) -> Unit {
    val step = 26 * u / (1 + index * 0.5f) // weitere Schichten feiner
    val shift = step * 0.5f * index
    val rows = (0..(h / step).toInt()).map { r ->
        r * step + step / 2 + shift to (0..(w / step).toInt()).map { c -> Offset(c * step + step / 2 + shift, r * step + step / 2 + shift) }
    }
    val band = h * 0.22f
    val dim = backdropAlpha(BG_GRID_ALPHA, level, l)
    val bright = backdropAlpha(BG_GRID_BAND_ALPHA, level, l)
    val dot = max(1.5f, 2.4f * u * sz)
    val period = 24f / l.speed
    return { t ->
        // Heller Streifen wandert von oben nach unten durch das Raster.
        val center = ((t + index * 7f) % period) / period * (h + 2 * band) - band
        rows.forEach { (y, points) ->
            val k = (1f - abs(y - center) / band).coerceAtLeast(0f)
            drawPoints(points, PointMode.Points, color.copy(alpha = dim + (bright - dim) * k), strokeWidth = dot, cap = StrokeCap.Round)
        }
    }
}

/**
 * Aurora: weiche Lichtbänder; jede Schicht bringt weitere Bänder mit eigenem Tempo.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param color Farbe
 * @param level Stufe (1 bis 3)
 * @param l Schicht
 * @param index laufende Nummer (ab 0)
 * @return Zeichenfunktion je Bildzeit
 */
private fun aurora(w: Float, h: Float, color: Color, level: Int, l: BackdropLayer, index: Int): DrawScope.(Float) -> Unit {
    val tints = listOf(color, lerp(color, BlockColors.Violet, 0.5f), lerp(color, Color.White, 0.3f))
    val a = backdropAlpha(BG_AURORA_ALPHA, level, l)
    return { t ->
        tints.forEachIndexed { i, tint ->
            val period = (40f + 12f * i) / l.speed // sehr langsam, jede Bahn eigenes Tempo
            val cx = w * (0.5f + 0.38f * sin(t / period * TAU + i * 2f + index * 1.3f))
            val cy = h * (0.12f + 0.22f * i + 0.1f * index)
            drawRect(
                Brush.radialGradient(listOf(tint.copy(alpha = if (i == 2) a * 0.6f else a), Color.Transparent), center = Offset(cx, cy), radius = w * 0.9f * l.size.coerceAtLeast(0.7f)),
            )
        }
    }
}

/**
 * Schlicht: ruhiger Verlauf (in [backdrop]); weitere Schichten bringen einen Verlauf von unten bzw. von der Seite.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param color Farbe
 * @param level Stufe (1 bis 3)
 * @param l Schicht
 * @param index laufende Nummer (ab 0)
 * @return Zeichenfunktion je Bildzeit
 */
private fun plain(w: Float, h: Float, color: Color, level: Int, l: BackdropLayer, index: Int): DrawScope.(Float) -> Unit {
    if (index == 0) return {}
    val a = backdropAlpha(BG_GLOW_ALPHA, level, l)
    val brush = if (index == 1) Brush.verticalGradient(0.5f to Color.Transparent, 1f to color.copy(alpha = a), startY = 0f, endY = h)
    else Brush.horizontalGradient(0f to color.copy(alpha = a * 0.7f), 0.5f to Color.Transparent, startX = 0f, endX = w)
    return { drawRect(brush) }
}

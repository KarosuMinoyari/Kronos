/*
 * Zeichnet die Kartenrahmen.
 */
package de.oscar.tagesplan.global.ui

import android.graphics.SweepGradient
import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.PathMeasure
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.graphics.toArgb
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_EDGE_DP
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_INNER_DP
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_MAX_LEVEL
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_RING_ALPHAS
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_RING_GAP_DP
import de.oscar.tagesplan.global.logik.FrameTicker.frameIntervalMs
import de.oscar.tagesplan.global.logik.FrameTicker.nextTick
import de.oscar.tagesplan.global.logik.ShopOptions.DefaultFps
import de.oscar.tagesplan.global.ui.theme.BlockColors
import kotlin.math.PI
import kotlin.math.max
import kotlin.math.sin
import kotlinx.coroutines.delay

private const val CYCLE_MS = 60_000L // gemeinsamer Takt; alle Perioden teilen 60 s, damit am Zyklusende nichts springt

/** Dauer des Aufbaus beim Hologramm-Rahmen */
private const val BUILD_MS = 1400L

/** ID des Hologramm-Rahmens, der sich als einziger aufbaut */
private const val HOLO = "frame_holo"

/** Rahmen mit Bewegung (Pulsieren, Glanz, Funken, Flimmern). */
private val MovingFrames = setOf("frame_segment", "frame_prism", "frame_counter", "frame_sparks", "frame_spectrum", HOLO)

/**
 * Kartenrahmen als Modifier: zeichnet die Form [frameId] hinter den Inhalt in der Rahmenfarbe [paint].
 * Verläufe laufen als Kreisverlauf um die Kartenmitte entlang der Kontur und drehen sich bei bewegten Rahmen mit dem Glanz (6 s).
 * [rebuildKey]: wechselt er (z. B. neuer Block), baut sich das Hologramm neu auf.
 * Animiert nur, solange [motion] true ist (Karte sichtbar und in den Optionen erlaubt), mit [fps] Bildern pro Sekunde (15/30/60).
 * [scale] verkleinert Linien und Abstände für Vorschauen.
 *
 * @param frameId Shop-ID des Kartenrahmens
 * @param paint Rahmenfarbe
 * @param motion true, wenn Bewegung erlaubt ist
 * @param fps Bilder pro Sekunde
 * @param scale Vergrößerungsfaktor der Linien
 * @param rebuildKey bei Änderung baut sich der Rahmen neu auf
 * @param level Stufe (1 bis 3)
 * @return Modifier mit Rahmen
 */
@Composable
fun Modifier.cardFrame(
    frameId: String,
    paint: CardPaint,
    motion: Boolean,
    fps: Int = DefaultFps,
    scale: Float = 1f,
    rebuildKey: Any? = null,
    level: Int = 1,
): Modifier {
    val color = paint.accent
    var time by remember { mutableFloatStateOf(0.9f) } // Sekunden im 60-s-Takt; Standbild für Vorschauen
    var build by remember { mutableFloatStateOf(1f) } // Aufbau 0..1, nur Hologramm
    val animate = motion && frameId in MovingFrames
    // Zeitbasiert: jede Lage kommt aus der Systemzeit, die Bildrate bestimmt nur, wie oft neu gezeichnet wird.
    LaunchedEffect(animate, fps) {
        if (animate) ticker(fps) { now -> time = (now % CYCLE_MS) / 1000f; true }
    }
    // Hologramm baut sich beim Erscheinen und bei jedem Blockwechsel kurz auf.
    val builds = animate && frameId == HOLO
    LaunchedEffect(builds, rebuildKey) {
        if (!builds) {
            build = 1f
            return@LaunchedEffect
        }
        val t0 = SystemClock.uptimeMillis()
        ticker(fps) { now ->
            build = ((now - t0) / BUILD_MS.toFloat()).coerceAtMost(1f)
            build < 1f
        }
    }
    // Pfade werden nur bei Größenwechsel neu gebaut; time/build werden erst beim Zeichnen gelesen (kein Neuaufbau).
    return drawWithCache {
        val u = density * scale
        /**
         * Strichbreite in px, mindestens 1.
         *
         * @param dp Länge in dp
         * @return Breite in px
         */
        fun w(dp: Float) = max(1f, dp * u)
        /**
         * Lage 0..1 in einem Zyklus von [seconds] (muss 60 teilen). Nur beim Zeichnen aufrufen.
         *
         * @param seconds Dauer eines Zyklus in Sekunden
         * @return Lage 0 bis 1
         */
        fun cycle(seconds: Float) = (time % seconds) / seconds
        val tau = 2 * PI.toFloat()
        val bright = lerp(color, Color.White, 0.55f)
        val center = Offset(size.width / 2, size.height / 2)
        val stops = (paint.stops + paint.stops.first()).map { it.toArgb() }.toIntArray() // geschlossen, ohne Naht
        val rotation = android.graphics.Matrix()
        val layer = Paint()
        /**
         * Ein Rahmen (Stufe 1 = nur dieser) mit der Außenkante [outer].
         *
         * @param outer Außenkante
         * @return Zeichenfunktion eines Rahmens
         */
        fun ring(outer: Rect): DrawScope.() -> Unit {
            val inner = outer.deflate(w(FRAME_INNER_DP))
            /**
             * Fasst einen Zeichenblock als Wert.
             *
             * @param block Block des Tagesplans
             * @return derselbe Block
             */
            fun draw(block: DrawScope.() -> Unit) = block
            return when (frameId) {
                "frame_bevel" -> {
                    val p = chamfer(outer, 16 * u)
                    draw { drawPath(p, color.copy(alpha = 0.85f), style = Stroke(w(1.5f))) }
                }
                "frame_double" -> {
                    val o = chamfer(outer, 18 * u)
                    val i = chamfer(inner, 15 * u)
                    draw {
                        glow(o, color, w(1.5f), 1f)
                        drawPath(o, color, style = Stroke(w(1.5f)))
                        drawPath(i, color.copy(alpha = 0.4f), style = Stroke(w(1f)))
                    }
                }
                "frame_segment" -> {
                    val o = chamfer(outer, 18 * u)
                    val b = brackets(outer, 30 * u, cut = 18 * u)
                    val dashes = PathEffect.dashPathEffect(floatArrayOf(22 * u, 6 * u))
                    draw {
                        val pulse = 0.55f + 0.45f * sin(cycle(6f) * tau) // sanftes Atmen, 6 s je Zyklus
                        glow(o, color, w(2f), pulse)
                        drawPath(o, color.copy(alpha = 0.7f), style = Stroke(w(1.5f), pathEffect = dashes))
                        drawPath(b, color, style = Stroke(w(3f)))
                    }
                }
                "frame_prism" -> {
                    val o = chamfer(outer, 20 * u)
                    val i = chamfer(inner, 17 * u)
                    val b = brackets(outer, 34 * u, cut = 20 * u)
                    val measure = measureOf(o)
                    draw {
                        glow(o, color, w(1.5f), 0.8f)
                        drawPath(o, color.copy(alpha = 0.8f), style = Stroke(w(1.5f)))
                        drawPath(i, color.copy(alpha = 0.3f), style = Stroke(w(1f)))
                        drawPath(b, color, style = Stroke(w(3f)))
                        sheen(measure, cycle(6f), bright, w(2f)) // Glanz läuft einmal pro 6 s um
                    }
                }
                // Ab hier: Stufen über Prisma.
                "frame_counter" -> {
                    val o = chamfer(outer, 20 * u)
                    val i = chamfer(inner, 17 * u)
                    val mo = measureOf(o)
                    val mi = measureOf(i)
                    draw {
                        glow(o, color, w(1.5f), 0.6f)
                        drawPath(o, color.copy(alpha = 0.75f), style = Stroke(w(1.5f)))
                        drawPath(i, color.copy(alpha = 0.35f), style = Stroke(w(1f)))
                        // Außen im, innen gegen den Uhrzeigersinn; begegnen sich zweimal je Umlauf.
                        sheen(mo, cycle(6f), bright, w(2f), length = 0.8f)
                        sheen(mi, 1f - cycle(6f), bright, w(1.5f), length = 0.6f, strength = 0.7f, reverse = true)
                    }
                }
                "frame_sparks" -> {
                    val o = chamfer(outer, 18 * u)
                    val b = brackets(outer, 14 * u, cut = 18 * u)
                    val m = measureOf(o)
                    draw {
                        drawPath(o, color.copy(alpha = 0.45f), style = Stroke(w(1f)))
                        val p = 0.5f + 0.5f * sin(cycle(4f) * tau) // Ecken atmen
                        glow(b, color, w(2f), p)
                        drawPath(b, color.copy(alpha = 0.55f + 0.45f * p), style = Stroke(w(2.5f)))
                        // Vier Funken im Uhrzeigersinn (15 s), zwei langsamere dagegen (30 s); jeder funkelt versetzt.
                        val sparks = List(4) { (cycle(15f) + it / 4f) % 1f } + List(2) { (1f - cycle(30f) + 0.125f + it / 2f) % 1f }
                        sparks.forEachIndexed { k, pos ->
                            val twinkle = 0.6f + 0.4f * sin((cycle(3f) + k * 0.37f) * tau)
                            val at = m.getPosition(pos * m.length)
                            drawCircle(color.copy(alpha = 0.10f * twinkle), w(6f), at)
                            drawCircle(color.copy(alpha = 0.25f * twinkle), w(3f), at)
                            drawCircle(bright.copy(alpha = twinkle), w(1.2f), at)
                        }
                    }
                }
                "frame_spectrum" -> {
                    val o = chamfer(outer, 20 * u)
                    val i = chamfer(inner, 17 * u)
                    val b = brackets(outer, 34 * u, cut = 20 * u)
                    val m = measureOf(o)
                    val all = BlockColors.All
                    val next = if (color in all) all[(all.indexOf(color) + 1) % all.size] else Color.White
                    val head = lerp(color, Color.White, 0.45f)
                    draw {
                        glow(o, color, w(1.5f), 0.7f)
                        drawPath(o, color.copy(alpha = 0.75f), style = Stroke(w(1.5f)))
                        drawPath(i, next.copy(alpha = 0.25f), style = Stroke(w(1f)))
                        val p = 0.5f + 0.5f * sin(cycle(4f) * tau)
                        drawPath(b, lerp(color, next, 0.35f * p), style = Stroke(w(3f)))
                        // Glanz als Verlauf: Schweif in der Nachbarfarbe, Kopf hell in Blockfarbe, 8 s je Umlauf.
                        val end = cycle(8f) * m.length
                        val tail = 0.3f * m.length
                        val pieces = 10
                        for (j in 0 until pieces) {
                            val f = (j + 1f) / pieces
                            val seg = segment(m, end - tail * (1f - j.toFloat() / pieces), end - tail * (1f - f))
                            val c = lerp(next, head, f)
                            val a = f * f
                            glow(seg, c, w(2f), a * 0.8f)
                            drawPath(seg, c.copy(alpha = a), style = Stroke(w(2f), cap = StrokeCap.Round))
                        }
                    }
                }
                HOLO -> {
                    val o = chamfer(outer, 22 * u)
                    val i = chamfer(inner, 19 * u)
                    val b = brackets(outer, 30 * u, cut = 22 * u)
                    val mo = measureOf(o)
                    val mi = measureOf(i)
                    // Feine Skala rechts innen (links liegt die Sanduhr): kurze Striche alle 32 dp.
                    val ticks = Path().apply {
                        var y = inner.top + 48 * u
                        while (y < inner.bottom - 48 * u) {
                            moveTo(inner.right, y); lineTo(inner.right - 5 * u, y)
                            y += 32 * u
                        }
                    }
                    val band = 36 * u
                    draw {
                        val flicker = 0.9f + 0.1f * sin(time * 31f) * sin(time * 7.7f) // kaum merkliches Flimmern
                        val k = build
                        val op = if (k >= 1f) o else segment(mo, 0f, k * mo.length)
                        val ip = if (k >= 1f) i else segment(mi, (1f - k) * mi.length, mi.length)
                        glow(op, color, w(1.5f), 0.6f * flicker)
                        drawPath(op, color.copy(alpha = 0.75f * flicker), style = Stroke(w(1.5f)))
                        drawPath(ip, color.copy(alpha = 0.3f * flicker), style = Stroke(w(1f)))
                        drawPath(ticks, color.copy(alpha = 0.3f * k * flicker), style = Stroke(w(1f)))
                        drawPath(b, color.copy(alpha = k * flicker), style = Stroke(w(3f)))
                        if (k < 1f) {
                            // Aufbau: heller Punkt an der Spitze der wachsenden Linie.
                            val at = mo.getPosition(k * mo.length)
                            drawCircle(color.copy(alpha = 0.25f), w(4f), at)
                            drawCircle(bright, w(1.5f), at)
                        } else {
                            // Scanlinie: ein Band wandert von oben nach unten und hellt nur den Rahmen auf, nie den Text.
                            val y = outer.top - band / 2 + cycle(5f) * (outer.height + band)
                            clipRect(top = y - band / 2, bottom = y + band / 2) {
                                glow(o, bright, w(2f), 0.6f)
                                drawPath(o, bright.copy(alpha = 0.8f), style = Stroke(w(2f)))
                                drawPath(i, bright.copy(alpha = 0.5f), style = Stroke(w(1.2f)))
                            }
                        }
                    }
                }
                else -> draw { // frame_line, gratis
                    drawRect(color.copy(alpha = 0.55f), outer.topLeft, outer.size, style = Stroke(w(1f)))
                }
            }
        }

        // Stufe 2/3: derselbe Rahmen nochmal, gestaffelt nach innen und blasser.
        val rings = (0 until level.coerceIn(1, FRAME_MAX_LEVEL)).map { ring(Rect(Offset.Zero, size).deflate(w(FRAME_EDGE_DP) + it * w(FRAME_RING_GAP_DP))) }
        val ringPaints = rings.indices.map { Paint().apply { alpha = FRAME_RING_ALPHAS[it] } }
        /** Zeichnet alle Rahmen der Stufe, innere blasser. */
        fun DrawScope.drawRings() = rings.forEachIndexed { i, draw ->
            if (i == 0) draw() else {
                drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), ringPaints[i]) }
                draw()
                drawIntoCanvas { it.restore() }
            }
        }

        // Über dem Inhalt (seit 1.26.0), auf die Karte zugeschnitten; bei Verlauf in einer Ebene, die anschließend mit
        // dem Kreisverlauf eingefärbt wird (Deckkraft bleibt).
        onDrawWithContent {
            drawContent()
            clipRect {
                if (!paint.isGradient) {
                    drawRings()
                } else {
                    val shader = SweepGradient(center.x, center.y, stops, null)
                    rotation.setRotate(360f * cycle(6f) - 90f, center.x, center.y)
                    shader.setLocalMatrix(rotation)
                    drawIntoCanvas { it.saveLayer(Rect(Offset.Zero, size), layer) }
                    drawRings()
                    drawRect(ShaderBrush(shader), blendMode = BlendMode.SrcIn)
                    drawIntoCanvas { it.restore() }
                }
            }
        }
    }
}

/**
 * Ruft [tick] etwa [fps]-mal pro Sekunde auf, jeweils im nächsten Display-Bild (kein Ruckeln durch Versatz).
 * Dazwischen schläft die Coroutine; bei 15 fps wird also nur jedes vierte Display-Bild neu gezeichnet.
 * Endet, wenn [tick] false liefert oder die Karte unsichtbar wird (LaunchedEffect bricht ab).
 *
 * @param fps Bilder pro Sekunde
 * @param tick wird je Bild aufgerufen; false beendet den Takt
 */
internal suspend fun ticker(fps: Int, tick: (now: Long) -> Boolean) {
    val interval = frameIntervalMs(fps)
    var planned = SystemClock.uptimeMillis()
    while (true) {
        val wait = planned - SystemClock.uptimeMillis()
        if (wait > 0) delay(wait)
        if (!withFrameMillis { tick(SystemClock.uptimeMillis()) }) return
        planned = nextTick(planned, SystemClock.uptimeMillis(), interval)
    }
}

/**
 * Rechteck mit abgeschrägten Ecken (Fase [c]).
 *
 * @param r Rechteck
 * @param c Größe der Fase
 * @return Pfad
 */
private fun chamfer(r: Rect, c: Float) = Path().apply {
    moveTo(r.left + c, r.top); lineTo(r.right - c, r.top); lineTo(r.right, r.top + c)
    lineTo(r.right, r.bottom - c); lineTo(r.right - c, r.bottom); lineTo(r.left + c, r.bottom)
    lineTo(r.left, r.bottom - c); lineTo(r.left, r.top + c); close()
}

/**
 * Vier Eckwinkel der Schenkellänge [len]; mit [cut] folgen sie einer abgeschrägten Ecke.
 *
 * @param r Rechteck
 * @param len Länge
 * @param cut Größe der Fase
 * @return Pfad
 */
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

/**
 * Teilstück der geschlossenen Kontur von [from] bis [to]; über den Startpunkt hinweg zusammengesetzt (in beide Richtungen).
 *
 * @param m Messung der Kontur
 * @param from Anfang bzw. Ausgangswert
 * @param to Ende bzw. Zielwert
 * @return Pfad des Teilstücks
 */
private fun segment(m: PathMeasure, from: Float, to: Float) = Path().apply {
    val len = m.length
    when {
        from < 0f -> {
            m.getSegment(len + from, len, this, true)
            m.getSegment(0f, to, this, true)
        }
        to > len -> {
            m.getSegment(from, len, this, true)
            m.getSegment(0f, to - len, this, true)
        }
        else -> m.getSegment(from, to, this, true)
    }
}

/**
 * Misst eine geschlossene Kontur.
 *
 * @param path Pfad
 * @return Messung
 */
private fun measureOf(path: Path) = PathMeasure().apply { setPath(path, true) }

/**
 * Glanz als Komet an Position [at] (0..1 der Kontur): Kopf hell, Schweif blasser.
 * [reverse] legt den Schweif auf die andere Seite (für Lauf gegen den Uhrzeigersinn).
 *
 * @param m Messung der Kontur
 * @param at Position auf der Kontur (0 bis 1)
 * @param color Farbe
 * @param width Breite
 * @param length Länge
 * @param strength Stärke (0 bis 1)
 * @param reverse true = gegen den Uhrzeigersinn
 */
private fun DrawScope.sheen(
    m: PathMeasure, at: Float, color: Color, width: Float,
    length: Float = 1f, strength: Float = 1f, reverse: Boolean = false,
) {
    val head = at * m.length
    listOf(0.18f to 0.22f, 0.09f to 0.45f, 0.035f to 1f).forEach { (l, a) ->
        val d = l * length * m.length
        val seg = if (reverse) segment(m, head, head + d) else segment(m, head - d, head)
        glow(seg, color, width, a * strength)
        drawPath(seg, color.copy(alpha = a * strength), style = Stroke(width, cap = StrokeCap.Round))
    }
}

/**
 * Weicher Schein ohne Unschärfe-Filter: zwei breite, sehr blasse Striche unter der Linie.
 *
 * @param path Pfad
 * @param color Farbe
 * @param width Breite
 * @param strength Stärke (0 bis 1)
 */
private fun DrawScope.glow(path: Path, color: Color, width: Float, strength: Float) {
    drawPath(path, color.copy(alpha = 0.07f * strength), style = Stroke(width * 8))
    drawPath(path, color.copy(alpha = 0.14f * strength), style = Stroke(width * 3.5f))
}

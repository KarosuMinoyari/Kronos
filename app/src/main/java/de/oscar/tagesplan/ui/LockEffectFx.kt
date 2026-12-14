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
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.lerp
import de.oscar.tagesplan.logic.EffectStrength
import de.oscar.tagesplan.logic.LockEffect
import de.oscar.tagesplan.logic.effectBand
import de.oscar.tagesplan.logic.effectCount
import de.oscar.tagesplan.logic.effectStrength
import de.oscar.tagesplan.logic.fbm
import de.oscar.tagesplan.logic.flameHeight
import de.oscar.tagesplan.logic.noise1
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin
import kotlin.random.Random

private const val FX_CYCLE_MS = 3_600_000L
private const val FX_MAX_FPS = 30 // reicht für weiche Bewegung, spart Akku
private const val STILL_TIME = 2.05f // Standbild (Bewegung aus, Shop-Liste)
private const val TAU = 2 * PI.toFloat()

private val Ice = Color(0xFFCDEEFF)
private val Bolt = Color(0xFFB9D6FF)
private val GlitchRed = Color(0xFFFF3B5C)
private val GlitchCyan = Color(0xFF22D3EE)

/**
 * Effekt auf der Sperrbildschirm-Karte (und Shop-Vorschau), nur am Rand und immer hinter dem Inhalt: die Mitte bleibt frei.
 * Alles wird auf die eigene Fläche zugeschnitten (clip). Bewegt sich nur, solange [animate] (Karte sichtbar und Bewegung an),
 * höchstens 30 Bilder/s; bei ausgeschaltetem Display ist die Karte gestoppt. [level] 1..3: Deckkraft, Randtiefe, Anzahl.
 * [accent] = gewählte Rahmenfarbe (färbt die Flammen). [scale] verkleinert Linienbreiten in kleinen Vorschauen.
 */
@Composable
fun Modifier.lockEffect(effect: LockEffect?, level: Int, animate: Boolean, fps: Int, accent: Color = DefaultCardAccent, scale: Float = 1f): Modifier {
    if (effect == null) return this
    var time by remember { mutableFloatStateOf(STILL_TIME) }
    LaunchedEffect(animate, fps, effect) {
        if (animate) ticker(minOf(fps, FX_MAX_FPS)) { now -> time = (now % FX_CYCLE_MS) / 1000f; true }
        else time = STILL_TIME
    }
    val s = effectStrength(level)
    return drawWithCache {
        val u = density * scale
        val w = size.width
        val h = size.height
        val band = effectBand(level, w, h)
        val draw: DrawScope.(Float) -> Unit = when (effect) {
            LockEffect.Flames -> flames(w, h, u, flameHeight(level, w, h), s, effectCount(9, level), accent)
            LockEffect.Frost -> frost(w, h, u, band, s, level)
            LockEffect.Lightning -> lightning(w, h, u, band, s, effectCount(3, level))
            LockEffect.Glitch -> glitch(w, h, u, band, s, level, animate)
        }
        onDrawBehind { clipRect { draw(time) } }
    }
}

/** Punkt am Rand: [edge] 0 oben, 1 rechts, 2 unten, 3 links; [along] entlang der Kante, [inward] vom Rand nach innen. */
private fun edgePoint(edge: Int, along: Float, inward: Float, w: Float, h: Float) = when (edge) {
    0 -> Offset(along, inward)
    1 -> Offset(w - inward, along)
    2 -> Offset(w - along, h - inward)
    else -> Offset(inward, h - along)
}

private fun edgeLength(edge: Int, w: Float, h: Float) = if (edge % 2 == 0) w else h

/** Weicher Randschein an allen vier Kanten, [depth] tief. */
private fun DrawScope.edgeGlow(color: Color, depth: Float) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(color, Color.Transparent), 0f, depth), size = Size(w, depth))
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, color), h - depth, h), Offset(0f, h - depth), Size(w, depth))
    drawRect(Brush.horizontalGradient(listOf(color, Color.Transparent), 0f, depth), size = Size(depth, h))
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color), w - depth, w), Offset(w - depth, 0f), Size(depth, h))
}

/**
 * Flammen am unteren Rand: drei weiche Schichten (hinten hoch und dunkel, vorne niedrig und hell), deren Kontur aus
 * überlagertem Rauschen und Sinuswellen züngelt; Verlauf hell am Kern → dunkel an der Spitze, Saum als Leuchten, Funken.
 * Farben aus der Akzentfarbe in drei Helligkeitsstufen.
 */
private fun flames(w: Float, h: Float, u: Float, height: Float, s: EffectStrength, sparks: Int, accent: Color): DrawScope.(Float) -> Unit {
    val dark = lerp(accent, Color.Black, 0.45f)
    val light = lerp(accent, Color.White, 0.7f)
    class Layer(val scale: Float, val tongue: Float, val speed: Float, val seed: Int, val alpha: Float, val tip: Color, val core: Color)
    val tongueWidth = 44 * u / (0.8f + 0.2f * s.count) // höhere Stufe: mehr, schmalere Zungen
    val layers = listOf(
        Layer(1.00f, tongueWidth * 1.25f, 1.1f, 3, 0.55f, dark, accent),
        Layer(0.78f, tongueWidth, 1.5f, 11, 0.70f, accent, light),
        Layer(0.50f, tongueWidth * 0.8f, 2.0f, 23, 0.85f, light, Color.White),
    )
    val step = 6 * u
    val points = (w / step).toInt() + 3
    val path = Path()
    val ys = FloatArray(points)
    val rnd = Random(5)
    class Spark(val x: Float, val life: Float, val phase: Float, val r: Float)
    val sparkList = List(sparks) { Spark(rnd.nextFloat() * w, 1.1f + rnd.nextFloat() * 1.4f, rnd.nextFloat(), (1.1f + rnd.nextFloat()) * u) }
    val glowTop = h - height * 1.3f
    val glow = Brush.verticalGradient(0f to Color.Transparent, 1f to accent.copy(alpha = 0.38f * s.alpha), startY = glowTop, endY = h)
    return { t ->
        drawRect(glow, Offset(0f, glowTop), Size(w, h - glowTop))
        layers.forEach { l ->
            val top = l.scale * height
            for (i in 0 until points) {
                val x = (i - 1) * step
                val drift = fbm(x / (l.tongue * 2.5f) + t * 0.25f, l.seed) // langsames Wandern der Grundhöhe
                val wave = 0.5f + 0.5f * sin(TAU * x / l.tongue + 3.2f * noise1(x / (l.tongue * 1.7f) + t * l.speed * 0.8f, l.seed + 9) - t * l.speed * 1.3f)
                val flicker = 0.75f + 0.25f * noise1(t * l.speed * 3f + x / l.tongue, l.seed + 21)
                ys[i] = h - top * (0.12f + 0.88f * (0.4f + 0.6f * drift) * wave.pow(1.6f) * flicker)
            }
            path.reset()
            path.moveTo(-step, h + step)
            path.lineTo(-step, ys[0])
            for (i in 1 until points) {
                val x0 = (i - 2) * step
                path.quadraticTo(x0, ys[i - 1], x0 + step / 2, (ys[i - 1] + ys[i]) / 2) // weiche Kontur durch Mittelpunkte
            }
            path.lineTo(w + step, h + step)
            path.close()
            val a = l.alpha * s.alpha
            // Saum zuerst: breiter, schwacher Strich wirkt wie weiche Kanten mit Leuchten.
            drawPath(path, l.tip.copy(alpha = 0.18f * a), style = Stroke(14 * u, join = StrokeJoin.Round))
            drawPath(path, l.tip.copy(alpha = 0.30f * a), style = Stroke(6 * u, join = StrokeJoin.Round))
            drawPath(
                path,
                Brush.verticalGradient(
                    0f to l.tip.copy(alpha = 0.15f * a), 0.45f to l.tip.copy(alpha = 0.75f * a), 1f to l.core.copy(alpha = a),
                    startY = h - top, endY = h,
                ),
            )
        }
        sparkList.forEach { sp ->
            val p = ((t / sp.life + sp.phase) % 1f)
            val y = h - p * height * 1.9f
            val x = sp.x + sin(t * 2f + sp.phase * 9f) * 10 * u + (noise1(t + sp.phase * 50f, 3) - 0.5f) * 14 * u
            drawCircle(light.copy(alpha = (1f - p) * 0.9f * s.alpha), sp.r * (1.3f - p * 0.6f), Offset(x, y))
        }
    }
}

/**
 * Frost: dauerhafte Eisschicht am ganzen Rand mit unregelmäßiger, leicht pulsierender Grenze, verzweigten Kristallen,
 * Glitzern und langsam wandernden Lichtreflexen.
 */
private fun frost(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int): DrawScope.(Float) -> Unit {
    val rnd = Random(17)
    // Eisbuckel entlang des Rands: bilden die unregelmäßige Grenze.
    class Bump(val edge: Int, val along: Float, val seed: Float)
    val spacing = 24 * u
    val bumps = (0..3).flatMap { e -> List((edgeLength(e, w, h) / spacing).toInt() + 1) { i -> Bump(e, i * spacing, rnd.nextFloat() * 40f) } }
    // Kristalle: Hauptast vom Rand nach innen, an drei Stellen Seitenäste (farnartig); feste Saat, ruhig.
    class Crystal(val lines: List<Pair<Offset, Offset>>, val phase: Float)
    val crystals = List(effectCount(14, level)) {
        val e = rnd.nextInt(4)
        val along = rnd.nextFloat() * edgeLength(e, w, h)
        val len = band * (0.55f + rnd.nextFloat() * 0.6f)
        val angle = (rnd.nextFloat() - 0.5f) * 1.2f
        val start = edgePoint(e, along, 0f, w, h)
        val tip = edgePoint(e, along + sin(angle) * len, cos(angle) * len, w, h)
        val lines = mutableListOf(start to tip)
        listOf(0.3f to 0.38f, 0.55f to 0.3f, 0.8f to 0.2f).forEach { (at, size) ->
            val base = Offset(start.x + (tip.x - start.x) * at, start.y + (tip.y - start.y) * at)
            val dir = Offset(tip.x - start.x, tip.y - start.y) / len
            listOf(-0.9f, 0.9f).forEach { turn ->
                val d = Offset(dir.x * cos(turn) - dir.y * sin(turn), dir.x * sin(turn) + dir.y * cos(turn))
                lines += base to base + d * (len * size)
            }
        }
        Crystal(lines, rnd.nextFloat() * TAU)
    }
    class Glint(val at: Offset, val rate: Float, val phase: Float)
    val glints = List(effectCount(22, level)) {
        val e = rnd.nextInt(4)
        Glint(edgePoint(e, rnd.nextFloat() * edgeLength(e, w, h), band * (0.05f + rnd.nextFloat() * 0.85f), w, h), 0.8f + rnd.nextFloat() * 1.6f, rnd.nextFloat() * TAU)
    }
    val crust = Ice.copy(alpha = 0.42f * s.alpha)
    val stroke = max(1f, 1.2f * u)
    return { t ->
        // Feste Eiskruste direkt am Rand, darüber die buckelige, atmende Grenze.
        edgeGlow(crust, band * 0.55f)
        bumps.forEach { b ->
            val r = band * (0.35f + 0.45f * fbm(b.seed + t * 0.04f, 2)) * (1f + 0.08f * sin(t * 0.8f + b.seed))
            val c = edgePoint(b.edge, b.along, 0f, w, h)
            drawCircle(Brush.radialGradient(listOf(Ice.copy(alpha = 0.30f * s.alpha), Color.Transparent), c, r), r, c)
        }
        // Lichtreflex: diagonaler heller Streifen wandert langsam über die Eisschicht (nur im Randstreifen).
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
        crystals.forEach { cr ->
            val c = Ice.copy(alpha = (0.55f + 0.25f * sin(t * 0.6f + cr.phase)) * s.alpha)
            cr.lines.forEach { (a, b) -> drawLine(c, a, b, strokeWidth = stroke, cap = StrokeCap.Round) }
        }
        glints.forEach { g ->
            val k = max(0f, sin(t * g.rate + g.phase)).pow(10) // kurzes Aufblitzen
            if (k > 0.02f) {
                val arm = (3 + 5 * k) * u
                val c = Color.White.copy(alpha = k * s.alpha)
                drawLine(c, g.at - Offset(arm, 0f), g.at + Offset(arm, 0f), stroke)
                drawLine(c, g.at - Offset(0f, arm), g.at + Offset(0f, arm), stroke)
                drawCircle(c, 1.6f * u, g.at)
            }
        }
    }
}

/**
 * Blitze: dauerhaft sichtbare, verzweigte Blitzbahnen am Rand, die sich ständig leicht verändern (Rauschen), flackern
 * und von einem Leuchten umgeben sind. Jede Bahn wandert langsam an ihrer Kante entlang.
 */
private fun lightning(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, count: Int): DrawScope.(Float) -> Unit {
    val rnd = Random(29)
    class Bahn(val edge: Int, val start: Float, val span: Float, val drift: Float, val seed: Int, val branches: List<Int>)
    val bahnen = List(count) { i ->
        Bahn(
            edge = i % 4, start = rnd.nextFloat(), span = 0.3f + rnd.nextFloat() * 0.2f,
            drift = (if (rnd.nextBoolean()) 1 else -1) * (0.008f + rnd.nextFloat() * 0.01f), seed = 100 + i * 17,
            branches = List(if (s.count > 1.5f) 3 else 2) { 3 + rnd.nextInt(10) },
        )
    }
    val segments = 16
    val path = Path()
    val branch = Path()
    val core = lerp(Bolt, Color.White, 0.6f)
    return { t ->
        edgeGlow(Bolt.copy(alpha = (0.16f + 0.06f * noise1(t * 4f, 1)) * s.alpha), band * 0.9f)
        bahnen.forEach { b ->
            val len = edgeLength(b.edge, w, h)
            val from = (((b.start + t * b.drift) % 1f + 1f) % 1f) * len * (1f - b.span)
            val step = (t * 11f).toInt() // kleines Zittern wechselt ~11 mal pro Sekunde
            val jitter = Random(b.seed * 7919 + step)
            val pts = List(segments + 1) { k ->
                val along = from + len * b.span * k / segments
                val inward = band * (0.18f + 0.55f * noise1(k * 0.7f + t * 1.6f, b.seed)) + (jitter.nextFloat() - 0.5f) * 5 * u
                edgePoint(b.edge, along, inward, w, h)
            }
            path.reset()
            path.moveTo(pts[0].x, pts[0].y)
            pts.drop(1).forEach { path.lineTo(it.x, it.y) }
            branch.reset()
            b.branches.forEach { k ->
                var p = pts[k.coerceAtMost(segments)]
                branch.moveTo(p.x, p.y)
                val alongBase = from + len * b.span * k / segments
                repeat(5) { j ->
                    val along = alongBase + (noise1(t * 1.3f + j + k * 3f, b.seed + 5) - 0.35f) * band * 0.5f * (j + 1)
                    val inward = band * (0.35f + 0.13f * (j + 1)) + (jitter.nextFloat() - 0.5f) * 4 * u
                    p = edgePoint(b.edge, along, inward, w, h)
                    branch.lineTo(p.x, p.y)
                }
            }
            // Flackern: ständige Helligkeitsschwankung, ab und zu ein heller Schlag.
            val surge = noise1(t * 2.3f, b.seed + 2)
            val fl = (0.55f + 0.45f * noise1(t * 9f, b.seed + 1)) * (if (surge > 0.75f) 1.35f else 1f) * s.alpha
            val round = StrokeJoin.Round
            drawPath(path, Bolt.copy(alpha = (0.10f * fl).coerceAtMost(1f)), style = Stroke(16 * u, cap = StrokeCap.Round, join = round))
            drawPath(path, Bolt.copy(alpha = (0.28f * fl).coerceAtMost(1f)), style = Stroke(6 * u, cap = StrokeCap.Round, join = round))
            drawPath(path, core.copy(alpha = (0.95f * fl).coerceAtMost(1f)), style = Stroke(1.8f * u, cap = StrokeCap.Round, join = round))
            drawPath(branch, Bolt.copy(alpha = (0.18f * fl).coerceAtMost(1f)), style = Stroke(6 * u, cap = StrokeCap.Round, join = round))
            drawPath(branch, core.copy(alpha = (0.7f * fl).coerceAtMost(1f)), style = Stroke(1.1f * u, cap = StrokeCap.Round, join = round))
        }
    }
}

/**
 * Glitch: ruhige Bildzeilen am Rand plus wiederkehrende Störungen (je Stufe öfter und länger) mit Farbversatz rot/cyan,
 * verschobenen Zeilen und Randversatz. Nur im oberen und unteren Viertel und an den Seiten, die Mitte bleibt ruhig.
 */
private fun glitch(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int, animate: Boolean): DrawScope.(Float) -> Unit {
    val period = 2.6f - 0.4f * (level - 1)
    val burst = 0.35f + 0.1f * (level - 1)
    val bars = effectCount(5, level)
    val lineGap = 3 * u
    val scan = Color.White.copy(alpha = 0.06f * s.alpha)
    return { tAnim ->
        val t = if (animate) tAnim else burst / 2 // Standbild mitten in einer Störung
        // Bildzeilen im oberen und unteren Randstreifen, immer da.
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
            // Randversatz: farbige Kanten links/rechts.
            drawRect(GlitchRed.copy(alpha = 0.28f * a), Offset(0f, 0f), Size(band * 0.25f, h))
            drawRect(GlitchCyan.copy(alpha = 0.28f * a), Offset(w - band * 0.25f, 0f), Size(band * 0.25f, h))
            repeat(bars) {
                val top = r.nextBoolean()
                val zone = h * 0.24f
                val yy = if (top) r.nextFloat() * zone else h - zone + r.nextFloat() * zone
                val sh = (3 + r.nextFloat() * 12) * u
                val x = r.nextFloat() * w * 0.5f - w * 0.1f
                val sw = w * (0.3f + r.nextFloat() * 0.6f)
                val shift = (5 + r.nextFloat() * 14) * u
                // Verschobene Zeile: heller Block, darum rot und cyan versetzt.
                drawRect(GlitchRed.copy(alpha = 0.45f * a), Offset(x - shift, yy), Size(sw, sh))
                drawRect(GlitchCyan.copy(alpha = 0.45f * a), Offset(x + shift, yy + sh * 0.35f), Size(sw, sh))
                drawRect(Color.White.copy(alpha = 0.18f * a), Offset(x + shift * 0.3f, yy + sh * 0.2f), Size(sw * 0.7f, sh * 0.35f))
            }
            // Seitenstörung: kurze senkrechte Streifen in den Seitenrändern.
            repeat(bars / 2 + 1) {
                val left = r.nextBoolean()
                val x = if (left) r.nextFloat() * band else w - r.nextFloat() * band
                val yy = r.nextFloat() * h
                drawRect((if (left) GlitchCyan else GlitchRed).copy(alpha = 0.4f * a), Offset(x, yy), Size((2 + r.nextFloat() * 5) * u, h * (0.05f + r.nextFloat() * 0.12f)))
            }
        }
    }
}

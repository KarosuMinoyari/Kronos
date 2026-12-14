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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.ImageShader
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.ShaderBrush
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import de.oscar.tagesplan.R
import de.oscar.tagesplan.logic.EffectStrength
import de.oscar.tagesplan.logic.LockEffect
import de.oscar.tagesplan.logic.boltStep
import de.oscar.tagesplan.logic.effectBand
import de.oscar.tagesplan.logic.effectCount
import de.oscar.tagesplan.logic.effectStrength
import de.oscar.tagesplan.logic.fbm
import de.oscar.tagesplan.logic.flameHeight
import de.oscar.tagesplan.logic.flameTongues
import de.oscar.tagesplan.logic.loopNoise
import de.oscar.tagesplan.logic.noise1
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.random.Random

private const val FX_CYCLE_MS = 3_600_000L
private const val FX_MAX_FPS = 30 // reicht für weiche Bewegung, spart Akku
private const val STILL_TIME = 2.05f // Standbild (Bewegung aus, Shop-Liste)
private const val TAU = 2 * PI.toFloat()

private val Ice = Color(0xFFCDEEFF)
private val GlitchRed = Color(0xFFFF3B5C)
private val GlitchCyan = Color(0xFF22D3EE)

/** Bilder des Flammen-Sprite-Sheets (res/drawable-nodpi/fx_flame_sheet.webp, siehe docs/credits.md). */
private const val FLAME_FRAMES = 4

/**
 * Effekt auf der Sperrbildschirm-Karte (und Shop-Vorschau), nur am Rand und immer hinter dem Inhalt: die Mitte bleibt frei.
 * Alles wird auf die eigene Fläche zugeschnitten (clip). Bewegt sich nur, solange [animate] (Karte sichtbar und Bewegung an),
 * höchstens 30 Bilder/s; bei ausgeschaltetem Display ist die Karte gestoppt. [level] 1..3: Deckkraft, Randtiefe, Anzahl.
 * [accent] = gewählte Rahmenfarbe (färbt Wellen, Flammen, Blitze). [scale] verkleinert Linien und Sprites in kleinen Vorschauen.
 * Texturen liegen in der APK (kein Netz), Herkunft und Lizenz in docs/credits.md.
 */
@Composable
fun Modifier.lockEffect(effect: LockEffect?, level: Int, animate: Boolean, fps: Int, accent: Color = DefaultCardAccent, scale: Float = 1f): Modifier {
    if (effect == null) return this
    var time by remember { mutableFloatStateOf(STILL_TIME) }
    val rate = minOf(fps, FX_MAX_FPS)
    LaunchedEffect(animate, rate, effect) {
        if (animate) ticker(rate) { now -> time = (now % FX_CYCLE_MS) / 1000f; true }
        else time = STILL_TIME
    }
    val sheet = if (effect == LockEffect.Flames) ImageBitmap.imageResource(R.drawable.fx_flame_sheet) else null
    val star = if (effect == LockEffect.Flames || effect == LockEffect.Frost) ImageBitmap.imageResource(R.drawable.fx_star) else null
    val ice = if (effect == LockEffect.Frost) ImageBitmap.imageResource(R.drawable.fx_ice) else null
    val s = effectStrength(level)
    return drawWithCache {
        val u = density * scale
        val w = size.width
        val h = size.height
        val band = effectBand(level, w, h)
        val draw: DrawScope.(Float) -> Unit = when (effect) {
            LockEffect.Waves -> waves(w, h, u, flameHeight(level, w, h), s, accent)
            LockEffect.Flames -> fire(w, h, u, flameHeight(level, w, h), s, level, accent, sheet!!, star!!)
            LockEffect.Frost -> frost(w, h, u, band, s, level, ice!!, star!!)
            LockEffect.Lightning -> lightning(w, h, u, band, s, level, accent, rate, animate)
            LockEffect.Glitch -> glitch(w, h, u, band, s, level, animate)
        }
        onDrawBehind { clipRect { draw(time) } }
    }
}

/** Punkt am Rand: [edge] 0 oben, 1 rechts, 2 unten, 3 links (im Uhrzeigersinn); [along] entlang der Kante, [inward] nach innen. */
private fun edgePoint(edge: Int, along: Float, inward: Float, w: Float, h: Float) = when (edge) {
    0 -> Offset(along, inward)
    1 -> Offset(w - inward, along)
    2 -> Offset(w - along, h - inward)
    else -> Offset(inward, h - along)
}

private fun edgeLength(edge: Int, w: Float, h: Float) = if (edge % 2 == 0) w else h

/** Bogenlänge auf dem Rand, an der [edge] beginnt (im Uhrzeigersinn ab links oben). */
private fun edgeStart(edge: Int, w: Float, h: Float) = when (edge) {
    0 -> 0f
    1 -> w
    2 -> w + h
    else -> 2 * w + h
}

/** Punkt bei Bogenlänge [s] rundherum (wiederholt sich nach dem Umfang), [inward] nach innen. */
private fun borderPoint(s: Float, inward: Float, w: Float, h: Float): Offset {
    val length = 2 * (w + h)
    var p = ((s % length) + length) % length
    for (e in 0..3) {
        val len = edgeLength(e, w, h)
        if (p < len || e == 3) return edgePoint(e, p, inward, w, h)
        p -= len
    }
    return Offset.Zero
}

/** Drehung eines nach oben zeigenden Sprites, damit es von der Kante [edge] nach innen zeigt. */
private fun inwardDegrees(edge: Int) = when (edge) {
    0 -> 180f
    1 -> 270f
    2 -> 0f
    else -> 90f
}

/**
 * Gehrung je Kante: Trapez von der Kante bis zu den Diagonalen aus den Ecken. Jede Kante zeichnet nur darin, so treffen
 * sich die Kanten an den Ecken sauber auf der Diagonalen (wie ein Bilderrahmen).
 */
private fun miters(w: Float, h: Float): List<Path> {
    val m = min(w, h) / 2
    return (0..3).map { e ->
        val len = edgeLength(e, w, h)
        Path().apply {
            val a = edgePoint(e, -1f, -1f, w, h)
            moveTo(a.x, a.y)
            edgePoint(e, len + 1f, -1f, w, h).let { lineTo(it.x, it.y) }
            edgePoint(e, len - m, m, w, h).let { lineTo(it.x, it.y) }
            edgePoint(e, m, m, w, h).let { lineTo(it.x, it.y) }
            close()
        }
    }
}

/** Weicher Randschein an allen vier Kanten, [depth] tief. */
private fun DrawScope.edgeGlow(color: Color, depth: Float, blend: BlendMode = BlendMode.SrcOver) {
    val w = size.width
    val h = size.height
    drawRect(Brush.verticalGradient(listOf(color, Color.Transparent), 0f, depth), size = Size(w, depth), blendMode = blend)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, color), h - depth, h), Offset(0f, h - depth), Size(w, depth), blendMode = blend)
    drawRect(Brush.horizontalGradient(listOf(color, Color.Transparent), 0f, depth), size = Size(depth, h), blendMode = blend)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color), w - depth, w), Offset(w - depth, 0f), Size(depth, h), blendMode = blend)
}

/**
 * Wellen (hieß bis 1.24 „Flammen“), rundherum: drei weiche Schichten (hinten hoch und dunkel, vorne niedrig und hell),
 * deren Kontur aus überlagertem Rauschen und Sinuswellen züngelt; Verlauf hell am Rand → dunkel an der Spitze, Saum als
 * Leuchten. Die Kontur läuft über den Umfang ohne Naht (loopNoise, ganzzahlige Wellenzahl), Ecken auf Gehrung.
 */
private fun waves(w: Float, h: Float, u: Float, height: Float, s: EffectStrength, accent: Color): DrawScope.(Float) -> Unit {
    val dark = lerp(accent, Color.Black, 0.45f)
    val light = lerp(accent, Color.White, 0.7f)
    val perimeter = 2 * (w + h)
    class Layer(val scale: Float, val waves: Int, val speed: Float, val seed: Int, val alpha: Float, val tip: Color, val core: Color)
    val tongue = 44 * u / (0.8f + 0.2f * s.count) // höhere Stufe: mehr, schmalere Wellen
    fun count(f: Float) = max(4, (perimeter / (tongue * f)).roundToInt()) // ganzzahlig: schließt sich rundherum
    val layers = listOf(
        Layer(1.00f, count(1.25f), 1.1f, 3, 0.55f, dark, accent),
        Layer(0.78f, count(1f), 1.5f, 11, 0.70f, accent, light),
        Layer(0.50f, count(0.8f), 2.0f, 23, 0.85f, light, Color.White),
    )
    val step = 6 * u
    val clips = miters(w, h)
    val path = Path()
    val noiseScale = tongue * 2.5f
    return { t ->
        edgeGlow(accent.copy(alpha = 0.30f * s.alpha), height * 1.2f)
        layers.forEach { l ->
            val top = l.scale * height
            val a = l.alpha * s.alpha
            fun heightAt(arc: Float): Float {
                val drift = loopNoise(arc / noiseScale + t * 0.25f, perimeter / noiseScale, l.seed)
                val wobble = loopNoise(arc / (noiseScale * 0.7f), perimeter / (noiseScale * 0.7f), l.seed + 9)
                val wave = 0.5f + 0.5f * sin(TAU * l.waves * arc / perimeter + 3.2f * wobble + 1.6f * noise1(t * l.speed * 0.8f, l.seed + 4) - t * l.speed * 1.3f)
                val flicker = 0.75f + 0.25f * noise1(t * l.speed * 3f + l.waves * arc / perimeter * 3f, l.seed + 21)
                return top * (0.12f + 0.88f * (0.4f + 0.6f * drift) * wave.pow(1.6f) * flicker)
            }
            for (e in 0..3) {
                val len = edgeLength(e, w, h)
                val start = edgeStart(e, w, h)
                val ext = top + step // über die Ecke hinaus, die Gehrung schneidet ab
                val n = ((len + 2 * ext) / step).toInt() + 1
                path.reset()
                edgePoint(e, -ext, -step, w, h).let { path.moveTo(it.x, it.y) }
                var prev = edgePoint(e, -ext, heightAt(start - ext), w, h)
                path.lineTo(prev.x, prev.y)
                for (i in 1..n) {
                    val along = -ext + i * step
                    val p = edgePoint(e, along, heightAt(start + along), w, h)
                    path.quadraticTo(prev.x, prev.y, (prev.x + p.x) / 2, (prev.y + p.y) / 2) // weiche Kontur durch Mittelpunkte
                    prev = p
                }
                path.lineTo(prev.x, prev.y)
                edgePoint(e, -ext + n * step, -step, w, h).let { path.lineTo(it.x, it.y) }
                path.close()
                clipPath(clips[e]) {
                    // Saum zuerst: breiter, schwacher Strich wirkt wie weiche Kanten mit Leuchten.
                    drawPath(path, l.tip.copy(alpha = 0.18f * a), style = Stroke(14 * u, join = StrokeJoin.Round))
                    drawPath(path, l.tip.copy(alpha = 0.30f * a), style = Stroke(6 * u, join = StrokeJoin.Round))
                    drawPath(
                        path,
                        Brush.linearGradient(
                            0f to l.tip.copy(alpha = 0.15f * a), 0.45f to l.tip.copy(alpha = 0.75f * a), 1f to l.core.copy(alpha = a),
                            start = edgePoint(e, 0f, top, w, h), end = edgePoint(e, 0f, 0f, w, h),
                        ),
                    )
                }
            }
        }
    }
}

/**
 * Flammen (seit 1.25.0): Flammenrand rundherum aus einem Sprite-Sheet mit echten Flammenzungen (Kenney, CC0), in der
 * Akzentfarbe eingefärbt und additiv überlagert (dunkler großer Körper, heller kleiner Kern). Jede Zunge wechselt ihr Bild
 * im Sheet, lodert in Höhe und Breite und schwankt; Leuchten am Rand, aufsteigende Funken. Stufe: Höhe und Dichte.
 */
private fun fire(w: Float, h: Float, u: Float, height: Float, s: EffectStrength, level: Int, accent: Color, sheet: ImageBitmap, star: ImageBitmap): DrawScope.(Float) -> Unit {
    val frameW = sheet.width / FLAME_FRAMES
    val frameH = sheet.height
    val body = ColorFilter.tint(lerp(accent, Color.Black, 0.15f), BlendMode.Modulate)
    val core = ColorFilter.tint(lerp(accent, Color.White, 0.7f), BlendMode.Modulate)
    val sparkTint = ColorFilter.tint(lerp(accent, Color.White, 0.5f), BlendMode.Modulate)
    val tongueWidth = height * 0.42f
    val rnd = Random(41)
    class Tongue(val edge: Int, val along: Float, val seed: Int, val size: Float, val rate: Float)
    val tongues = (0..3).flatMap { e ->
        val len = edgeLength(e, w, h)
        val n = flameTongues(len + tongueWidth, tongueWidth, level)
        List(n) { i -> Tongue(e, (i + 0.5f) / n * (len + tongueWidth) - tongueWidth / 2 + (rnd.nextFloat() - 0.5f) * tongueWidth * 0.4f, rnd.nextInt(1000), 0.7f + rnd.nextFloat() * 0.3f, 8f + rnd.nextFloat() * 5f) }
    }
    class Spark(val edge: Int, val along: Float, val life: Float, val phase: Float)
    val sparks = List(effectCount(12, level)) { val e = rnd.nextInt(4); Spark(e, rnd.nextFloat() * edgeLength(e, w, h), 0.9f + rnd.nextFloat() * 1.2f, rnd.nextFloat()) }
    val clips = miters(w, h)
    val src = IntSize(frameW, frameH)
    return { t ->
        edgeGlow(accent.copy(alpha = (0.34f + 0.06f * noise1(t * 3f, 5)) * s.alpha), height * 1.1f)
        for (e in 0..3) clipPath(clips[e]) {
            tongues.forEach { tg ->
                if (tg.edge != e) return@forEach
                val lick = 0.55f + 0.45f * noise1(t * 2.2f + tg.seed, tg.seed) // lodern
                val hh = height * tg.size * lick
                val ww = (tongueWidth * (0.85f + 0.3f * noise1(t * 1.7f + tg.seed, tg.seed + 1))).roundToInt().coerceAtLeast(1)
                val frame = Math.floorMod((t * tg.rate).toInt() + tg.seed, FLAME_FRAMES) // Bild aus dem Sprite-Sheet
                val sway = sin(t * 2.4f + tg.seed) * 4f // Grad
                val base = edgePoint(e, tg.along, -2 * u, w, h)
                translate(base.x, base.y) {
                    rotate(inwardDegrees(e) + sway, pivot = Offset.Zero) {
                        drawImage(sheet, IntOffset(frame * frameW, 0), src, IntOffset(-ww / 2, -hh.roundToInt()), IntSize(ww, hh.roundToInt().coerceAtLeast(1)), alpha = 0.9f * s.alpha, colorFilter = body, blendMode = BlendMode.Plus)
                        val cw = (ww * 0.6f).roundToInt().coerceAtLeast(1)
                        val ch = (hh * 0.55f).roundToInt().coerceAtLeast(1)
                        drawImage(sheet, IntOffset(frame * frameW, 0), src, IntOffset(-cw / 2, -ch), IntSize(cw, ch), alpha = 0.8f * s.alpha, colorFilter = core, blendMode = BlendMode.Plus)
                    }
                }
            }
        }
        sparks.forEach { sp ->
            val p = (t / sp.life + sp.phase) % 1f
            val at = edgePoint(sp.edge, sp.along + sin(t * 2f + sp.phase * 9f) * 10 * u, p * height * 1.5f, w, h)
            val r = ((7 - 3 * p) * u).roundToInt().coerceAtLeast(1)
            drawImage(star, IntOffset.Zero, IntSize(star.width, star.height), IntOffset(at.x.roundToInt() - r, at.y.roundToInt() - r), IntSize(2 * r, 2 * r), alpha = (1f - p) * s.alpha, colorFilter = sparkTint, blendMode = BlendMode.Plus)
        }
    }
}

/**
 * Frost: dauerhafte Eisschicht am ganzen Rand aus einer Eistextur (ambientCG, CC0), zum Inneren ausgeblendet, darüber
 * buckelige, leicht pulsierende Grenze, verzweigte Kristalle, Glitzern (Stern-Sprite) und wandernde Lichtreflexe.
 */
private fun frost(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int, ice: ImageBitmap, star: ImageBitmap): DrawScope.(Float) -> Unit {
    val rnd = Random(17)
    class Bump(val edge: Int, val along: Float, val seed: Float)
    val spacing = 24 * u
    val bumps = (0..3).flatMap { e -> List((edgeLength(e, w, h) / spacing).toInt() + 1) { i -> Bump(e, i * spacing, rnd.nextFloat() * 40f) } }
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
    val iceBrush = ShaderBrush(ImageShader(ice, TileMode.Repeated, TileMode.Repeated))
    val iceTint = ColorFilter.tint(Ice, BlendMode.Modulate)
    val stroke = max(1f, 1.2f * u)
    val bounds = Rect(0f, 0f, w, h)
    val starSize = IntSize(star.width, star.height)
    return { t ->
        // Eistextur im Randstreifen, nach innen weich ausgeblendet (Ebene + DstIn-Maske), Deckkraft pulsiert leicht.
        drawIntoCanvas { it.saveLayer(bounds, Paint()) }
        val depth = band * (1f + 0.06f * sin(t * 0.7f))
        drawRect(iceBrush, alpha = (0.75f + 0.1f * sin(t * 0.5f)) * s.alpha, colorFilter = iceTint)
        // Innen ganz löschen, im Randstreifen nach innen zunehmend (DstOut): Eis nur am Rand, Mitte frei.
        val erase = Color.Black
        drawRect(erase, Offset(depth, depth), Size(w - 2 * depth, h - 2 * depth), blendMode = BlendMode.DstOut)
        drawRect(Brush.verticalGradient(listOf(Color.Transparent, erase), 0f, depth), size = Size(w, depth), blendMode = BlendMode.DstOut)
        drawRect(Brush.verticalGradient(listOf(erase, Color.Transparent), h - depth, h), Offset(0f, h - depth), Size(w, depth), blendMode = BlendMode.DstOut)
        drawRect(Brush.horizontalGradient(listOf(Color.Transparent, erase), 0f, depth), size = Size(depth, h), blendMode = BlendMode.DstOut)
        drawRect(Brush.horizontalGradient(listOf(erase, Color.Transparent), w - depth, w), Offset(w - depth, 0f), Size(depth, h), blendMode = BlendMode.DstOut)
        drawIntoCanvas { it.restore() }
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
                val r = ((5 + 9 * k) * u).roundToInt().coerceAtLeast(1)
                drawImage(star, IntOffset.Zero, starSize, IntOffset(g.at.x.roundToInt() - r, g.at.y.roundToInt() - r), IntSize(2 * r, 2 * r), alpha = k * s.alpha, blendMode = BlendMode.Plus)
            }
        }
    }
}

/**
 * Blitze (seit 1.25.0 neu): dünne, fast weiße Kernlinie mit starkem farbigem Leuchten aus zwei breiteren, schwächeren
 * Strichen (additiv). Die Bahn besteht aus kurzen geraden Segmenten mit harten Zickzack-Winkeln und kleinen spitzen
 * Verzweigungen und wandert rundherum am Rand; mehrere Bahnen zeitversetzt. Am Kopf am hellsten, nach hinten ausklingend.
 * Die Form wird alle 2 bis 4 Bilder neu gewürfelt ([boltStep]); nur dann werden die Pfade neu gebaut, sonst wiederverwendet.
 */
private fun lightning(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int, accent: Color, fps: Int, animate: Boolean): DrawScope.(Float) -> Unit {
    val perimeter = 2 * (w + h)
    val count = effectCount(2, level) // 2 · 3 · 5
    val chunks = 4
    val fade = floatArrayOf(1f, 0.7f, 0.45f, 0.22f) // Kopf → Ende
    class Bolt(val speed: Float, val offset: Float) {
        val paths = List(chunks) { Path() }
        var head = Offset.Zero
        var bright = 1f
        var strike = false
    }
    val bolts = List(count) { i -> Bolt(perimeter / (6f + (i % 3) * 1.5f), i.toFloat() / count * perimeter) }
    val trail = perimeter * 0.18f
    val core = lerp(accent, Color.White, 0.85f)
    val coreWidth = (1.4f + 0.4f * level) * u
    val glowWidth = (5f + 2.5f * level) * u
    var cached = Long.MIN_VALUE
    fun rebuild(t: Float, step: Long) {
        bolts.forEachIndexed { i, b ->
            val r = Random(step * 131 + i)
            b.bright = 0.7f + 0.3f * r.nextFloat()
            b.strike = r.nextFloat() < 0.12f // kurzer heller Schlag
            val head = (t * b.speed + b.offset) % perimeter
            b.paths.forEach { it.reset() }
            var arc = 0f
            var sign = if (r.nextBoolean()) 1f else -1f
            var k = 0
            var prev: Offset? = null
            while (arc <= trail) {
                val c = min(chunks - 1, (arc / trail * chunks).toInt())
                val inward = band * 0.35f + sign * band * 0.22f * (0.4f + 0.6f * r.nextFloat())
                val p = borderPoint(head - arc, inward, w, h)
                if (k == 0) b.head = p
                val path = b.paths[c]
                if (prev == null) path.moveTo(p.x, p.y) else { path.moveTo(prev.x, prev.y); path.lineTo(p.x, p.y) }
                // Kleine Verzweigung in spitzem Winkel nach innen, 2-3 Segmente.
                if (k > 1 && arc < trail * 0.7f && r.nextFloat() < 0.16f) {
                    var bArc = head - arc
                    var bIn = inward
                    path.moveTo(p.x, p.y)
                    repeat(2 + r.nextInt(2)) {
                        bArc += (if (r.nextBoolean()) 1 else -1) * (4 + r.nextFloat() * 6) * u
                        bIn += (8 + r.nextFloat() * 8) * u
                        borderPoint(bArc, min(bIn, band * 1.1f), w, h).let { q -> path.lineTo(q.x, q.y) }
                    }
                }
                prev = p
                sign = -sign
                arc += (10 + r.nextFloat() * 10) * u
                k++
            }
        }
    }
    return { t ->
        val frame = if (animate) floor(t * fps).toLong() else 0L
        val step = boltStep(frame)
        if (step != cached) {
            rebuild(t, step)
            cached = step
        }
        if (bolts.any { it.strike }) edgeGlow(accent.copy(alpha = 0.22f * s.alpha), band * 1.2f, BlendMode.Plus)
        bolts.forEach { b ->
            val flash = if (b.strike) 1.5f else 1f
            // Leuchten am Kopf, wandert mit der Bahn.
            val r = band * (0.7f + 0.2f * level)
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = (0.45f * b.bright * flash * s.alpha).coerceAtMost(1f)), Color.Transparent), b.head, r), r, b.head, blendMode = BlendMode.Plus)
            b.paths.forEachIndexed { c, path ->
                val a = b.bright * fade[c] * flash * s.alpha
                drawPath(path, accent.copy(alpha = (0.16f * a).coerceAtMost(1f)), style = Stroke(glowWidth * 2.2f, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
                drawPath(path, accent.copy(alpha = (0.38f * a).coerceAtMost(1f)), style = Stroke(glowWidth, cap = StrokeCap.Round, join = StrokeJoin.Round), blendMode = BlendMode.Plus)
                drawPath(path, core.copy(alpha = (0.95f * a).coerceAtMost(1f)), style = Stroke(coreWidth, cap = StrokeCap.Square, join = StrokeJoin.Miter), blendMode = BlendMode.Plus)
            }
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
                val zone = h * 0.24f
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
        }
    }
}

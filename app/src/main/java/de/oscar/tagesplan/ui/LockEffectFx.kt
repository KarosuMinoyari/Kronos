package de.oscar.tagesplan.ui

import androidx.compose.foundation.layout.PaddingValues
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
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.TileMode
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.drawscope.withTransform
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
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
/** Ab diesem Anteil der Reichweite blendet jeder Effekt zur Mitte hin aus (weich, ohne harte Kante). */
private const val FADE_FROM = 0.4f

private val Ice = Color(0xFFCDEEFF)
private val GlitchRed = Color(0xFFFF3B5C)
private val GlitchCyan = Color(0xFF22D3EE)

/** Bilder je Sheet (res/drawable-nodpi, Herkunft in docs/credits.md). */
private const val FIRE_FRAMES = 5
private const val BOLT_FRAMES = 3
private const val BURST_FRAMES = 4

/**
 * Effekt auf der Sperrbildschirm-Karte (und Shop-Vorschau). Seit 1.26.0 über dem Inhalt und unter dem Rahmen: diesen
 * Modifier nach [cardFrame] setzen. [bleed] = Abstand bis zum Bildschirmrand (sichere Fläche), so reicht der Effekt
 * bis ganz an den Rand. Jeder Effekt wird zur Mitte hin weich ausgeblendet (Maske), die Mitte bleibt frei.
 * Bewegt sich nur, solange [animate] (Karte sichtbar und Bewegung an), höchstens 30 Bilder/s. [level] 1..3: Deckkraft,
 * Tiefe, Anzahl. [accent] = gewählte Rahmenfarbe. [scale] verkleinert Sprites und Linien in kleinen Vorschauen.
 * Texturen liegen in der APK (kein Netz).
 */
@Composable
fun Modifier.lockEffect(
    effect: LockEffect?,
    level: Int,
    animate: Boolean,
    fps: Int,
    accent: Color = DefaultCardAccent,
    scale: Float = 1f,
    bleed: PaddingValues = PaddingValues(0.dp),
): Modifier {
    if (effect == null) return this
    var time by remember { mutableFloatStateOf(STILL_TIME) }
    val rate = minOf(fps, FX_MAX_FPS)
    LaunchedEffect(animate, rate, effect) {
        if (animate) ticker(rate) { now -> time = (now % FX_CYCLE_MS) / 1000f; true }
        else time = STILL_TIME
    }
    fun need(vararg e: LockEffect) = effect in e
    val fire = if (need(LockEffect.Flames)) ImageBitmap.imageResource(R.drawable.fx_fire_particles) else null
    val bolts = if (need(LockEffect.Lightning)) ImageBitmap.imageResource(R.drawable.fx_bolts) else null
    val bursts = if (need(LockEffect.Lightning)) ImageBitmap.imageResource(R.drawable.fx_bursts) else null
    val ice = if (need(LockEffect.Frost)) ImageBitmap.imageResource(R.drawable.fx_ice) else null
    val glint = if (need(LockEffect.Frost)) ImageBitmap.imageResource(R.drawable.fx_ice_glint) else null
    val dot = if (need(LockEffect.Frost)) ImageBitmap.imageResource(R.drawable.fx_dot) else null
    val s = effectStrength(level)
    return drawWithCache {
        val left = bleed.calculateLeftPadding(layoutDirection).toPx()
        val top = bleed.calculateTopPadding().toPx()
        val w = size.width + left + bleed.calculateRightPadding(layoutDirection).toPx()
        val h = size.height + top + bleed.calculateBottomPadding().toPx()
        val u = density * scale
        val band = effectBand(level, w, h)
        val height = flameHeight(level, w, h)
        var reachX = band * 1.5f
        var reachY = band * 1.5f
        val draw: DrawScope.(Float) -> Unit = when (effect) {
            LockEffect.Waves -> { reachX = height * 1.25f; reachY = reachX; waves(w, h, u, height, s, accent) }
            LockEffect.Flames -> { reachX = height * 1.2f; reachY = reachX; fire(w, h, u, height, s, level, accent, fire!!) }
            LockEffect.Frost -> { reachX = band * 1.3f; reachY = reachX; frost(w, h, u, band, s, level, ice!!, glint!!, dot!!) }
            LockEffect.Lightning -> { reachX = band * 1.7f; reachY = reachX; lightning(w, h, band, s, level, accent, bolts!!, bursts!!, rate, animate) }
            LockEffect.Glitch -> { reachY = h * 0.3f; glitch(w, h, u, band, s, level, animate) }
        }
        val bounds = Rect(0f, 0f, w, h)
        val layer = Paint()
        onDrawWithContent {
            drawContent()
            translate(-left, -top) {
                clipRect(0f, 0f, w, h) {
                    // Eigene Ebene: die Ausblend-Maske wirkt nur auf den Effekt, nie auf den Inhalt darunter.
                    drawIntoCanvas { it.saveLayer(bounds, layer) }
                    draw(time)
                    fadeToCenter(w, h, reachX, reachY)
                    drawIntoCanvas { it.restore() }
                }
            }
        }
    }
}

/**
 * Weiche Maske zur Mitte: innen alles löschen (DstOut), dazwischen Verläufe; an den inneren Ecken ein Kreisverlauf,
 * damit die Grenze rund und ohne Kerben um die Ecken läuft.
 */
private fun DrawScope.fadeToCenter(w: Float, h: Float, rx: Float, ry: Float) {
    val erase = Color.Black
    val out = BlendMode.DstOut
    val x0 = rx * FADE_FROM
    val y0 = ry * FADE_FROM
    if (w > 2 * rx && h > 2 * ry) drawRect(erase, Offset(rx, ry), Size(w - 2 * rx, h - 2 * ry), blendMode = out)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, erase), y0, ry), Offset(rx, y0), Size(max(0f, w - 2 * rx), ry - y0), blendMode = out)
    drawRect(Brush.verticalGradient(listOf(erase, Color.Transparent), h - ry, h - y0), Offset(rx, h - ry), Size(max(0f, w - 2 * rx), ry - y0), blendMode = out)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, erase), x0, rx), Offset(x0, ry), Size(rx - x0, max(0f, h - 2 * ry)), blendMode = out)
    drawRect(Brush.horizontalGradient(listOf(erase, Color.Transparent), w - rx, w - x0), Offset(w - rx, ry), Size(rx - x0, max(0f, h - 2 * ry)), blendMode = out)
    val r = min(rx - x0, ry - y0)
    listOf(Offset(rx, ry), Offset(w - rx, ry), Offset(w - rx, h - ry), Offset(rx, h - ry)).forEachIndexed { i, c ->
        val corner = Offset(if (i == 0 || i == 3) 0f else w - rx, if (i < 2) 0f else h - ry)
        drawRect(Brush.radialGradient(listOf(erase, Color.Transparent), c, r), corner, Size(rx, ry), blendMode = out)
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

/** Kante und Stelle entlang der Kante bei Bogenlänge [s] rundherum (wiederholt sich nach dem Umfang). */
private fun borderAt(s: Float, w: Float, h: Float): Pair<Int, Float> {
    val length = 2 * (w + h)
    var p = ((s % length) + length) % length
    for (e in 0..2) {
        val len = edgeLength(e, w, h)
        if (p < len) return e to p
        p -= len
    }
    return 3 to p
}

/** Weicher Randschein an allen vier Kanten, [depth] tief. */
private fun DrawScope.edgeGlow(color: Color, depth: Float, w: Float, h: Float, blend: BlendMode = BlendMode.SrcOver) {
    drawRect(Brush.verticalGradient(listOf(color, Color.Transparent), 0f, depth), size = Size(w, depth), blendMode = blend)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, color), h - depth, h), Offset(0f, h - depth), Size(w, depth), blendMode = blend)
    drawRect(Brush.horizontalGradient(listOf(color, Color.Transparent), 0f, depth), size = Size(depth, h), blendMode = blend)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color), w - depth, w), Offset(w - depth, 0f), Size(depth, h), blendMode = blend)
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

/** Ein Bild aus einem waagerechten Sheet mittig um [center] zeichnen, [dw] × [dh] groß. */
private fun DrawScope.sprite(sheet: ImageBitmap, frame: Int, frames: Int, center: Offset, dw: Float, dh: Float, alpha: Float, tint: ColorFilter?) {
    val fw = sheet.width / frames
    val iw = dw.roundToInt().coerceAtLeast(1)
    val ih = dh.roundToInt().coerceAtLeast(1)
    drawImage(
        sheet, IntOffset(frame * fw, 0), IntSize(fw, sheet.height),
        IntOffset((center.x - iw / 2f).roundToInt(), (center.y - ih / 2f).roundToInt()), IntSize(iw, ih),
        alpha = alpha.coerceIn(0f, 1f), colorFilter = tint, blendMode = BlendMode.Plus,
    )
}

/**
 * Wellen (hieß bis 1.24 „Flammen“), rundherum: drei weiche Schichten (hinten hoch und dunkel, vorne niedrig und hell),
 * Kontur aus überlagertem Rauschen und Sinuswellen; Verlauf hell am Rand → dunkel an der Spitze, Saum als Leuchten.
 * Ohne Naht über den Umfang (loopNoise, ganzzahlige Wellenzahl), Ecken auf Gehrung.
 */
private fun waves(w: Float, h: Float, u: Float, height: Float, s: EffectStrength, accent: Color): DrawScope.(Float) -> Unit {
    val dark = lerp(accent, Color.Black, 0.45f)
    val light = lerp(accent, Color.White, 0.7f)
    val perimeter = 2 * (w + h)
    class Layer(val scale: Float, val waves: Int, val speed: Float, val seed: Int, val alpha: Float, val tip: Color, val core: Color)
    val tongue = 44 * u / (0.8f + 0.2f * s.count)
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
        edgeGlow(accent.copy(alpha = 0.30f * s.alpha), height * 1.2f, w, h)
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
                val ext = top + step
                val n = ((len + 2 * ext) / step).toInt() + 1
                path.reset()
                edgePoint(e, -ext, -step, w, h).let { path.moveTo(it.x, it.y) }
                var prev = edgePoint(e, -ext, heightAt(start - ext), w, h)
                path.lineTo(prev.x, prev.y)
                for (i in 1..n) {
                    val along = -ext + i * step
                    val p = edgePoint(e, along, heightAt(start + along), w, h)
                    path.quadraticTo(prev.x, prev.y, (prev.x + p.x) / 2, (prev.y + p.y) / 2)
                    prev = p
                }
                path.lineTo(prev.x, prev.y)
                edgePoint(e, -ext + n * step, -step, w, h).let { path.lineTo(it.x, it.y) }
                path.close()
                clipPath(clips[e]) {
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
 * Flammen (seit 1.26.0 als Partikelfeuer): an jedem Emitter rundherum steigen Flammenwolken aus echten Feuertexturen
 * (Kenney Particle Pack, CC0) auf, drehen sich, wachsen erst und schrumpfen dann, färben sich vom hellen Kern über die
 * Akzentfarbe zu dunkel und blenden aus; additiv überlagert ergibt das lebendiges Feuer. Glut am Rand als Leuchten.
 * Zufall nur je Partikel-Generation (ohne Zustand, nur aus der Zeit). Stufe: Höhe und Dichte.
 */
private fun fire(w: Float, h: Float, u: Float, height: Float, s: EffectStrength, level: Int, accent: Color, sheet: ImageBitmap): DrawScope.(Float) -> Unit {
    val hot = lerp(accent, Color.White, 0.8f)
    val dark = lerp(accent, Color.Black, 0.55f)
    // Farbe nach Alter: heller Kern → Akzent → dunkel; vorab in 8 Stufen, damit beim Zeichnen nichts neu entsteht.
    val tints = List(8) { i ->
        val a = i / 7f
        ColorFilter.tint(if (a < 0.35f) lerp(hot, accent, a / 0.35f) else lerp(accent, dark, (a - 0.35f) / 0.65f), BlendMode.Modulate)
    }
    val spacing = height * 0.42f
    val perParticle = 3
    class Emitter(val edge: Int, val along: Float, val seed: Int, val life: Float)
    val rnd = Random(41)
    val emitters = (0..3).flatMap { e ->
        val len = edgeLength(e, w, h)
        val n = flameTongues(len + spacing, spacing, level)
        List(n) { i -> Emitter(e, (i + 0.5f) / n * (len + spacing) - spacing / 2, rnd.nextInt(100_000), 0.85f + rnd.nextFloat() * 0.5f) }
    }
    return { t ->
        edgeGlow(accent.copy(alpha = (0.40f + 0.08f * noise1(t * 3f, 5)) * s.alpha), height * 0.9f, w, h, BlendMode.Plus)
        emitters.forEach { em ->
            for (k in 0 until perParticle) {
                val cycle = t / em.life + k.toFloat() / perParticle + (em.seed % 97) / 97f
                val gen = floor(cycle).toInt()
                val a = cycle - gen // Alter 0..1
                val r = Random(em.seed * 31 + k * 7 + gen * 131)
                val frame = r.nextInt(FIRE_FRAMES)
                val side = (r.nextFloat() - 0.5f) * spacing * 0.9f + sin(t * 3f + em.seed) * 5 * u * a
                val size = height * (0.55f + 0.45f * sin(PI.toFloat() * min(1f, a * 1.4f))) * (0.75f + 0.5f * r.nextFloat())
                val inward = a * height * 0.85f - size * 0.2f
                val spin = (r.nextFloat() - 0.5f) * 90f
                val alpha = min(1f, a / 0.12f) * (1f - a).pow(0.8f) * 0.85f * s.alpha
                val c = edgePoint(em.edge, em.along + side, inward, w, h)
                rotate(r.nextFloat() * 360f + spin * a, pivot = c) {
                    sprite(sheet, frame, FIRE_FRAMES, c, size, size, alpha, tints[(a * 7).toInt().coerceIn(0, 7)])
                }
            }
        }
    }
}

/**
 * Frost: Eisschicht am ganzen Rand aus einer Eistextur (ambientCG Ice 002, CC0), darüber eine zweite, langsam wandernde
 * Eisebene als Glanz (ambientCG Ice 001, additiv), buckelige pulsierende Grenze, wandernde Lichtreflexe und weiche
 * glitzernde Lichtpunkte (Kenney circle_05). Seit 1.26.0 ohne gezeichnete Kristall-Linien und Sterne.
 */
private fun frost(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int, ice: ImageBitmap, glint: ImageBitmap, dot: ImageBitmap): DrawScope.(Float) -> Unit {
    val rnd = Random(17)
    class Bump(val edge: Int, val along: Float, val seed: Float)
    val spacing = 24 * u
    val bumps = (0..3).flatMap { e -> List((edgeLength(e, w, h) / spacing).toInt() + 1) { i -> Bump(e, i * spacing, rnd.nextFloat() * 40f) } }
    class Sparkle(val at: Offset, val rate: Float, val phase: Float)
    val sparkles = List(effectCount(26, level)) {
        val e = rnd.nextInt(4)
        Sparkle(edgePoint(e, rnd.nextFloat() * edgeLength(e, w, h), band * (0.05f + rnd.nextFloat() * 0.8f), w, h), 0.8f + rnd.nextFloat() * 1.6f, rnd.nextFloat() * TAU)
    }
    val iceBrush = ShaderBrush(ImageShader(ice, TileMode.Repeated, TileMode.Repeated))
    val glintBrush = ShaderBrush(ImageShader(glint, TileMode.Repeated, TileMode.Repeated))
    val iceTint = ColorFilter.tint(Ice, BlendMode.Modulate)
    return { t ->
        edgeGlow(Ice.copy(alpha = 0.18f * s.alpha), band * 1.1f, w, h)
        drawRect(iceBrush, size = Size(w, h), alpha = (0.75f + 0.1f * sin(t * 0.5f)) * s.alpha, colorFilter = iceTint)
        // Glanzebene wandert langsam schräg (die Textur verschiebt sich, die Fläche bleibt), pulsiert leicht.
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
            val r = band * (0.35f + 0.45f * fbm(b.seed + t * 0.04f, 2)) * (1f + 0.08f * sin(t * 0.8f + b.seed))
            val c = edgePoint(b.edge, b.along, 0f, w, h)
            drawCircle(Brush.radialGradient(listOf(Ice.copy(alpha = 0.26f * s.alpha), Color.Transparent), c, r), r, c)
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
            if (k > 0.02f) sprite(dot, 0, 1, g.at, (4 + 8 * k) * u, (4 + 8 * k) * u, k * s.alpha, null)
        }
    }
}

/**
 * Blitze (seit 1.26.0 aus Texturen): Blitzbahnen aus echten Blitz-Sprites (Kenney spark_05/06/07, CC0), aneinandergereiht
 * entlang der Kante, wandern rundherum; mehrere Bahnen zeitversetzt. Jedes Stück zweimal additiv: breit in der Akzentfarbe
 * (Leuchten), schmal fast weiß (Kern). Am Kopf eine Entladung (spark_01..04), nach hinten ausklingend. Bild, Spiegelung,
 * Lage und Helligkeit werden alle 2 bis 4 Bilder neu gewürfelt ([boltStep]), dazwischen bleibt alles zwischengespeichert.
 */
private fun lightning(w: Float, h: Float, band: Float, s: EffectStrength, level: Int, accent: Color, bolts: ImageBitmap, bursts: ImageBitmap, fps: Int, animate: Boolean): DrawScope.(Float) -> Unit {
    val perimeter = 2 * (w + h)
    val count = effectCount(2, level) // 2 · 3 · 5
    val pieces = 4
    val fade = floatArrayOf(1f, 0.72f, 0.48f, 0.26f) // Kopf → Ende
    val segLen = band * 2.4f
    val segW = band * (0.5f + 0.12f * level) // Stufe: dicker
    val glowTint = ColorFilter.tint(accent, BlendMode.Modulate)
    val coreTint = ColorFilter.tint(lerp(accent, Color.White, 0.8f), BlendMode.Modulate)
    class Piece(var center: Offset = Offset.Zero, var angle: Float = 0f, var frame: Int = 0, var flip: Boolean = false, var len: Float = 0f)
    class Bahn(val speed: Float, val offset: Float) {
        val parts = List(pieces) { Piece() }
        var head = Offset.Zero
        var burst = 0
        var burstAngle = 0f
        var bright = 1f
        var strike = false
    }
    val bahnen = List(count) { i -> Bahn(perimeter / (6f + (i % 3) * 1.5f), i.toFloat() / count * perimeter) }
    var cached = Long.MIN_VALUE
    fun rebuild(t: Float, step: Long) {
        bahnen.forEachIndexed { i, b ->
            val r = Random(step * 131 + i)
            b.bright = 0.7f + 0.3f * r.nextFloat()
            b.strike = r.nextFloat() < 0.12f
            val head = (t * b.speed + b.offset) % perimeter
            b.parts.forEachIndexed { j, p ->
                val arc = head - (j + 0.5f) * segLen * 0.85f
                val (edge, along) = borderAt(arc, w, h)
                p.center = edgePoint(edge, along, band * (0.32f + (r.nextFloat() - 0.5f) * 0.18f), w, h)
                p.angle = (edge * 90f + 90f) + (r.nextFloat() - 0.5f) * 10f // Sprite steht senkrecht → entlang der Kante drehen
                p.frame = r.nextInt(BOLT_FRAMES)
                p.flip = r.nextBoolean()
                p.len = segLen * (0.85f + 0.3f * r.nextFloat())
            }
            val (edge, along) = borderAt(head, w, h)
            b.head = edgePoint(edge, along, band * 0.32f, w, h)
            b.burst = r.nextInt(BURST_FRAMES)
            b.burstAngle = r.nextFloat() * 360f
        }
    }
    return { t ->
        val step = boltStep(if (animate) floor(t * fps).toLong() else 0L)
        if (step != cached) {
            rebuild(t, step)
            cached = step
        }
        if (bahnen.any { it.strike }) edgeGlow(accent.copy(alpha = 0.25f * s.alpha), band * 1.3f, w, h, BlendMode.Plus)
        bahnen.forEach { b ->
            val flash = if (b.strike) 1.5f else 1f
            b.parts.forEachIndexed { j, p ->
                val a = b.bright * fade[j] * flash * s.alpha
                withTransform({
                    rotate(p.angle, p.center)
                    if (p.flip) scale(-1f, 1f, p.center)
                }) {
                    sprite(bolts, p.frame, BOLT_FRAMES, p.center, segW * 1.9f, p.len, 0.7f * a, glowTint)
                    sprite(bolts, p.frame, BOLT_FRAMES, p.center, segW, p.len, 0.95f * a, coreTint)
                }
            }
            rotate(b.burstAngle, b.head) {
                val size = band * (1.4f + 0.25f * level)
                sprite(bursts, b.burst, BURST_FRAMES, b.head, size * 1.4f, size * 1.4f, 0.6f * b.bright * flash * s.alpha, glowTint)
                sprite(bursts, b.burst, BURST_FRAMES, b.head, size, size, 0.9f * b.bright * flash * s.alpha, coreTint)
            }
        }
    }
}

/**
 * Glitch: ruhige Bildzeilen am Rand plus wiederkehrende Störungen (je Stufe öfter und länger) mit Farbversatz rot/cyan,
 * verschobenen Zeilen und Randversatz. Nur im oberen und unteren Teil und an den Seiten, die Mitte bleibt ruhig.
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

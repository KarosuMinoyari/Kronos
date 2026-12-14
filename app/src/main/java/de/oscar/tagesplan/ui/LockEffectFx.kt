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
import de.oscar.tagesplan.logic.BOLT_GLOW_ALPHA
import de.oscar.tagesplan.logic.BOLT_HEAD_GLOW_ALPHA
import de.oscar.tagesplan.logic.BOLT_HEAD_GLOW_SCALE
import de.oscar.tagesplan.logic.BOLT_TEXTURE_SCALE
import de.oscar.tagesplan.logic.boltLine
import de.oscar.tagesplan.logic.BOLT_JOIN_ROWS
import de.oscar.tagesplan.logic.BOLT_SLICES
import de.oscar.tagesplan.logic.BOLT_WOBBLE_FPS
import de.oscar.tagesplan.logic.effectFps
import de.oscar.tagesplan.logic.boltThickness
import de.oscar.tagesplan.logic.EffectStrength
import de.oscar.tagesplan.logic.LockEffect
import de.oscar.tagesplan.logic.boltPulses
import de.oscar.tagesplan.logic.boltTrail
import de.oscar.tagesplan.logic.EFFECT_LAYER_FADE
import de.oscar.tagesplan.logic.effectAlpha
import de.oscar.tagesplan.logic.effectDepth
import de.oscar.tagesplan.logic.effectLayers
import de.oscar.tagesplan.logic.pulseAlpha
import de.oscar.tagesplan.logic.pulseHead
import de.oscar.tagesplan.logic.effectBand
import de.oscar.tagesplan.logic.effectCount
import de.oscar.tagesplan.logic.effectStrength
import de.oscar.tagesplan.logic.fbm
import de.oscar.tagesplan.logic.flameHeight
import de.oscar.tagesplan.logic.flameTongues
import de.oscar.tagesplan.logic.loopNoise
import de.oscar.tagesplan.logic.WAVE_LENGTH_DP
import de.oscar.tagesplan.logic.WAVE_LENGTH_OLD_DP
import de.oscar.tagesplan.logic.waveCount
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
private const val STILL_TIME = 2.05f // Standbild (Bewegung aus, Shop-Liste)
private const val TAU = 2 * PI.toFloat()
/** Ab diesem Anteil der Reichweite blendet jeder Effekt zur Mitte hin aus (weich, ohne harte Kante). */
private const val FADE_FROM = 0.4f

private val Ice = Color(0xFFCDEEFF)
private val GlitchRed = Color(0xFFFF3B5C)
private val GlitchCyan = Color(0xFF22D3EE)

/** Bilder je Sheet (res/drawable-nodpi, Herkunft in docs/credits.md). */
private const val FIRE_FRAMES = 5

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
    val rate = effectFps(effect, fps)
    LaunchedEffect(animate, rate, effect) {
        if (animate) ticker(rate) { now -> time = (now % FX_CYCLE_MS) / 1000f; true }
        else time = STILL_TIME
    }
    fun need(vararg e: LockEffect) = effect in e
    val fire = if (need(LockEffect.Flames)) ImageBitmap.imageResource(R.drawable.fx_fire_particles) else null
    val strip = if (need(LockEffect.Lightning)) ImageBitmap.imageResource(R.drawable.fx_bolt_strip) else null
    val ice = if (need(LockEffect.Frost)) ImageBitmap.imageResource(R.drawable.fx_ice) else null
    val glint = if (need(LockEffect.Frost)) ImageBitmap.imageResource(R.drawable.fx_ice_glint) else null
    val fine = if (need(LockEffect.Frost)) ImageBitmap.imageResource(R.drawable.fx_ice_fine) else null
    val dot = if (need(LockEffect.Frost, LockEffect.Flames)) ImageBitmap.imageResource(R.drawable.fx_dot) else null
    // Deckkraft zentral aus der Logik (seit 1.27.0 für alle außer Blitze um ein Drittel gesenkt).
    val s = effectStrength(level).copy(alpha = effectAlpha(effect, level))
    return drawWithCache {
        val left = bleed.calculateLeftPadding(layoutDirection).toPx()
        val top = bleed.calculateTopPadding().toPx()
        val w = size.width + left + bleed.calculateRightPadding(layoutDirection).toPx()
        val h = size.height + top + bleed.calculateBottomPadding().toPx()
        val u = density * scale
        val band = effectBand(level, w, h)
        val height = flameHeight(level, w, h)
        val reachX: Float
        val reachY: Float
        when (effect) {
            LockEffect.Waves -> { reachX = height * 1.25f; reachY = reachX }
            LockEffect.Flames -> { reachX = height * 1.2f; reachY = reachX }
            LockEffect.Frost -> { reachX = band * 1.3f; reachY = reachX }
            LockEffect.Lightning -> { reachX = band * 1.7f; reachY = reachX }
            LockEffect.Glitch -> { reachX = band * 1.5f; reachY = h * 0.3f }
        }
        // Seit 1.30.0 Rahmenschichten (Stufe 1/2/3 = 1/2/3 Schichten, gestaffelt nach innen, alle innerhalb der
        // Rahmentiefe). Jede Schicht einmal hier aufgebaut (Geometrie zwischengespeichert), je Bild nur gezeichnet.
        val depth = effectDepth(effect, level, w, h)
        class Built(val inset: Float, val lw: Float, val lh: Float, val speed: Float, val phase: Float, val draw: DrawScope.(Float) -> Unit)
        val layers = effectLayers(effect, level).map { l ->
            val i = l.inset * depth
            val lw = w - 2 * i
            val lh = h - 2 * i
            val ls = s.copy(alpha = s.alpha * l.alpha)
            val fn: DrawScope.(Float) -> Unit = when (effect) {
                LockEffect.Waves -> waves(lw, lh, u, height * l.size, ls, accent)
                // Innere Schichten lichter (größerer Abstand der Emitter), damit es nicht zu viele Sprites werden.
                LockEffect.Flames -> fire(lw, lh, u, height * l.size, height * 0.42f / l.size, ls, level, accent, fire!!, dot!!)
                LockEffect.Frost -> frost(lw, lh, u, band * l.size, ls, level, ice!!, glint!!, fine!!, dot!!)
                LockEffect.Lightning -> lightning(w, h, band, ls, level, accent, strip!!, animate)
                LockEffect.Glitch -> glitch(w, h, u, band, ls, level, animate)
            }
            Built(i, lw, lh, l.speed, l.phase, fn)
        }
        val fade = EFFECT_LAYER_FADE * depth
        val bounds = Rect(0f, 0f, w, h)
        val layer = Paint()
        onDrawWithContent {
            drawContent()
            translate(-left, -top) {
                clipRect(0f, 0f, w, h) {
                    // Eigene Ebene: die Ausblend-Maske wirkt nur auf den Effekt, nie auf den Inhalt darunter.
                    drawIntoCanvas { it.saveLayer(bounds, layer) }
                    layers.forEach { b ->
                        val t = time * b.speed + b.phase
                        if (b.inset <= 0f) b.draw(this, t)
                        else translate(b.inset, b.inset) {
                            // Innere Schicht in eigener Ebene: ihre Masken (Frost löscht innen) treffen nur sie selbst.
                            drawIntoCanvas { it.saveLayer(Rect(0f, 0f, b.lw, b.lh), layer) }
                            b.draw(this, t)
                            softenOuterEdge(fade, b.lw, b.lh)
                            drawIntoCanvas { it.restore() }
                        }
                    }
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

/** Äußeren Rand einer inneren Schicht weich einblenden: am Rand ganz gelöscht, nach [fade] nach innen unverändert. */
private fun DrawScope.softenOuterEdge(fade: Float, w: Float, h: Float) {
    if (fade <= 0f) return
    val erase = Color.Black
    val out = BlendMode.DstOut
    drawRect(Brush.verticalGradient(listOf(erase, Color.Transparent), 0f, fade), size = Size(w, fade), blendMode = out)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, erase), h - fade, h), Offset(0f, h - fade), Size(w, fade), blendMode = out)
    drawRect(Brush.horizontalGradient(listOf(erase, Color.Transparent), 0f, fade), size = Size(fade, h), blendMode = out)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, erase), w - fade, w), Offset(w - fade, 0f), Size(fade, h), blendMode = out)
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
 * Wellen (hieß bis 1.24 „Flammen“), rundherum: fünf weiche Schichten (hinten hoch und dunkel, vorne niedrig und hell),
 * Kontur aus überlagertem Rauschen und Sinuswellen; Verlauf hell am Rand → dunkel an der Spitze, Saum als Leuchten,
 * feine Schaumlinien auf den vorderen Kämmen. Ohne Naht über den Umfang (loopNoise, ganzzahlige Wellenzahl), Ecken auf Gehrung.
 */
private fun waves(w: Float, h: Float, u: Float, height: Float, s: EffectStrength, accent: Color): DrawScope.(Float) -> Unit {
    val dark = lerp(accent, Color.Black, 0.5f)
    val light = lerp(accent, Color.White, 0.7f)
    val perimeter = 2 * (w + h)
    class Layer(val scale: Float, val waves: Int, val speed: Float, val seed: Int, val alpha: Float, val tip: Color, val core: Color, val foam: Boolean)
    // Wellenlänge zentral (WAVE_LENGTH_DP), in allen Stufen gleich; ganzzahlige Anzahl je Schicht, damit sich die Kontur schließt.
    fun count(f: Float) = waveCount(perimeter / u, f)
    val pace = WAVE_LENGTH_OLD_DP / WAVE_LENGTH_DP // Wellenberge wandern gleich schnell wie vor 1.27.1
    val layers = listOf(
        Layer(1.00f, count(1.4f), 0.9f, 3, 0.45f, dark, lerp(dark, accent, 0.5f), false),
        Layer(0.85f, count(1.15f), 1.2f, 7, 0.55f, lerp(dark, accent, 0.5f), accent, false),
        Layer(0.70f, count(1f), 1.5f, 11, 0.65f, accent, light, false),
        Layer(0.55f, count(0.85f), 1.8f, 17, 0.75f, lerp(accent, light, 0.5f), light, true),
        Layer(0.40f, count(0.7f), 2.2f, 23, 0.85f, light, Color.White, true),
    )
    val step = 6 * u
    val clips = miters(w, h)
    val path = Path()
    val noiseScale = WAVE_LENGTH_OLD_DP * u * 2.5f // Höhenverlauf wie vorher
    val foamStroke = Stroke(max(1f, 1.1f * u), join = StrokeJoin.Round)
    return { t ->
        edgeGlow(accent.copy(alpha = 0.30f * s.alpha), height * 1.2f, w, h)
        layers.forEach { l ->
            val top = l.scale * height
            val a = l.alpha * s.alpha
            fun heightAt(arc: Float): Float {
                val drift = loopNoise(arc / noiseScale + t * 0.25f, perimeter / noiseScale, l.seed)
                val wobble = loopNoise(arc / (noiseScale * 0.7f), perimeter / (noiseScale * 0.7f), l.seed + 9)
                val wave = 0.5f + 0.5f * sin(TAU * l.waves * arc / perimeter + 3.2f * wobble + 1.6f * noise1(t * l.speed * 0.8f, l.seed + 4) - t * l.speed * 1.3f * pace)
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
                    // Schaum: feine helle Linie auf dem Kamm (Rand der Fläche außerhalb der Karte wird abgeschnitten).
                    if (l.foam) drawPath(path, Color.White.copy(alpha = 0.45f * a), style = foamStroke)
                }
            }
        }
    }
}

/**
 * Flammen (Partikelfeuer): an jedem Emitter rundherum steigen Flammenwolken aus echten Feuertexturen (Kenney Particle
 * Pack, CC0) auf, drehen sich, wachsen erst und schrumpfen dann, färben sich vom hellen Kern über die Akzentfarbe zu dunkel
 * und blenden aus; additiv. Seit 1.27.0 vier Partikel je Emitter in deutlich verschiedenen Größen und kleine Funken.
 * Zufall nur je Partikel-Generation (ohne Zustand, nur aus der Zeit). Stufe: Höhe und Dichte.
 */
private fun fire(w: Float, h: Float, u: Float, height: Float, spacing: Float, s: EffectStrength, level: Int, accent: Color, sheet: ImageBitmap, dot: ImageBitmap): DrawScope.(Float) -> Unit {
    val hot = lerp(accent, Color.White, 0.8f)
    val dark = lerp(accent, Color.Black, 0.55f)
    val tints = List(8) { i ->
        val a = i / 7f
        ColorFilter.tint(if (a < 0.35f) lerp(hot, accent, a / 0.35f) else lerp(accent, dark, (a - 0.35f) / 0.65f), BlendMode.Modulate)
    }
    val sparkTint = ColorFilter.tint(hot, BlendMode.Modulate)
    val perParticle = 4
    class Emitter(val edge: Int, val along: Float, val seed: Int, val life: Float)
    val rnd = Random(41)
    val emitters = (0..3).flatMap { e ->
        val len = edgeLength(e, w, h)
        val n = flameTongues(len + spacing, spacing, level)
        List(n) { i -> Emitter(e, (i + 0.5f) / n * (len + spacing) - spacing / 2, rnd.nextInt(100_000), 0.85f + rnd.nextFloat() * 0.5f) }
    }
    class Spark(val edge: Int, val along: Float, val life: Float, val phase: Float, val size: Float)
    val sparks = List(effectCount(28, level)) { val e = rnd.nextInt(4); Spark(e, rnd.nextFloat() * edgeLength(e, w, h), 0.7f + rnd.nextFloat() * 1.1f, rnd.nextFloat(), (1.5f + rnd.nextFloat() * 2f) * u) }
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
                // Größen von klein bis groß: kleine Zungen züngeln höher, große bleiben am Rand.
                val big = r.nextFloat()
                val size = height * (0.55f + 0.45f * sin(PI.toFloat() * min(1f, a * 1.4f))) * (0.4f + 0.95f * big)
                val inward = a * height * (0.95f - 0.25f * big) - size * 0.2f
                val spin = (r.nextFloat() - 0.5f) * 90f
                val alpha = min(1f, a / 0.12f) * (1f - a).pow(0.8f) * 0.85f * s.alpha
                val c = edgePoint(em.edge, em.along + side, inward, w, h)
                rotate(r.nextFloat() * 360f + spin * a, pivot = c) {
                    sprite(sheet, frame, FIRE_FRAMES, c, size, size, alpha, tints[(a * 7).toInt().coerceIn(0, 7)])
                }
            }
        }
        sparks.forEach { sp ->
            val p = (t / sp.life + sp.phase) % 1f
            val at = edgePoint(sp.edge, sp.along + sin(t * 2.5f + sp.phase * 9f) * 8 * u, p * height * 1.3f, w, h)
            sprite(dot, 0, 1, at, sp.size * (1.2f - 0.6f * p), sp.size * (1.2f - 0.6f * p), (1f - p) * s.alpha, sparkTint)
        }
    }
}

/**
 * Frost: Eisschicht am ganzen Rand aus Eistexturen in drei Größen (ambientCG Ice 002 groß, Ice 001 als wandernder Glanz,
 * Ice 003 halb so groß für feine Kristalle und Verästelungen; alle CC0, additiv), buckelige pulsierende Grenze, wandernde
 * Lichtreflexe und Glitzern in zwei Größen (viele feine, wenige größere Lichtpunkte, Kenney circle_05).
 */
private fun frost(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int, ice: ImageBitmap, glint: ImageBitmap, fine: ImageBitmap, dot: ImageBitmap): DrawScope.(Float) -> Unit {
    val rnd = Random(17)
    class Bump(val edge: Int, val along: Float, val seed: Float)
    val spacing = 20 * u
    val bumps = (0..3).flatMap { e -> List((edgeLength(e, w, h) / spacing).toInt() + 1) { i -> Bump(e, i * spacing, rnd.nextFloat() * 40f) } }
    class Sparkle(val at: Offset, val rate: Float, val phase: Float, val size: Float)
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

/** Bahnen im Blitz-Sheet (fx_bolt_strip.webp: drei waagerechte Bahnen untereinander, je 512 × 128). */
private const val BOLT_ROWS = 3

/**
 * Blitze (seit 1.27.0 neu): Die Blitz-Textur (Kenney spark_05/06/07, CC0) liegt fest und nahtlos rundherum am Rand
 * (Kacheln je Kante genau eingepasst, Ecken treffen sich auf der Innenlinie), ist aber durchsichtig. Sichtbar wird sie
 * nur, wo ein Puls ([pulseHead], [pulseAlpha]) gerade drüberläuft: am Kopf schlagartig hell, dahinter weich ausklingend.
 * Die Textur selbst bewegt sich nicht; sie wackelt nur durch schnelles Wechseln zwischen 4 Varianten derselben Bahn
 * (gespiegelt/leicht versetzt, [BOLT_WOBBLE_FPS] Bilder/s). Additiv: breit in der Akzentfarbe (Leuchten) und schmal fast weiß (Kern),
 * Randschein nur am Kopf. Kacheln werden einmal berechnet; je Bild nur beleuchtete Scheiben gezeichnet.
 * Seit 1.29.1: Bahn direkt am äußersten Rand, Textur 28 % größer, mindestens zwei gegenüberliegende Pulse,
 * doppelt so langes Ausklingen, stärkeres Leuchten (Konstanten in logic/LockEffects.kt).
 * Stufe: Anzahl der Pulse, Länge des Pulses, Dicke und Leuchten.
 */
private fun lightning(w: Float, h: Float, band: Float, s: EffectStrength, level: Int, accent: Color, strip: ImageBitmap, animate: Boolean): DrawScope.(Float) -> Unit {
    val perimeter = 2 * (w + h)
    val thick = boltThickness(level, band) // Stufe: dicker
    val line = boltLine(level, band) // direkt am äußersten Rand
    val glow = 1.5f + 0.25f * level // Stufe: breiteres Leuchten
    val rowH = strip.height / BOLT_ROWS
    val glowTint = ColorFilter.tint(accent, BlendMode.Modulate)
    val coreTint = ColorFilter.tint(lerp(accent, Color.White, 0.85f), BlendMode.Modulate)
    // Scheibe in den Koordinaten ihrer Kante: [x0]..[x1] entlang der Kante (ganze Pixel, lückenlos und ohne Überlappung,
    // sonst hellen sich die Stöße additiv auf), nach innen um die Mittellinie [line].
    class Slice(val x0: Int, val x1: Int, val row: Int, val srcX: Int, val srcW: Int, val arc: Float)
    val rnd = Random(53)
    // Kacheln über die ganze Kantenlänge; an den Ecken schneidet die Gehrung ([miters]) sauber auf der Diagonalen, so
    // läuft die Bogenlänge ohne Sprung um die Ecke.
    val edges = (0..3).map { e ->
        val len = edgeLength(e, w, h)
        val tiles = max(1, (len / (band * 1.8f * BOLT_TEXTURE_SCALE)).roundToInt())
        val tileLen = len / tiles
        (0 until tiles).flatMap { i ->
            val row = BOLT_JOIN_ROWS[rnd.nextInt(BOLT_JOIN_ROWS.size)]
            List(BOLT_SLICES) { k ->
                val from = i * tileLen + k * tileLen / BOLT_SLICES
                val to = i * tileLen + (k + 1) * tileLen / BOLT_SLICES
                val x0 = strip.width * k / BOLT_SLICES
                Slice(from.roundToInt(), to.roundToInt(), row, x0, strip.width * (k + 1) / BOLT_SLICES - x0, edgeStart(e, w, h) + (from + to) / 2)
            }
        }
    }
    val clips = miters(w, h)
    val pulses = boltPulses(level)
    val trail = boltTrail(level) * perimeter
    val heads = FloatArray(pulses)
    return { t ->
        for (i in 0 until pulses) heads[i] = pulseHead(t, i, pulses, perimeter)
        val variant = if (animate) Math.floorMod((t * BOLT_WOBBLE_FPS).toInt(), 4) else 0
        val flip = if (variant % 2 == 1) -1f else 1f
        val shift = (if (variant >= 2) 1f else -1f) * thick * 0.05f
        // Sanfter Randschein nur direkt am Kopf.
        heads.forEach { head ->
            val (edge, along) = borderAt(head, w, h)
            val c = edgePoint(edge, along, line, w, h)
            val r = band * (1.1f + 0.3f * level) * BOLT_HEAD_GLOW_SCALE
            drawCircle(Brush.radialGradient(listOf(accent.copy(alpha = BOLT_HEAD_GLOW_ALPHA * s.alpha), Color.Transparent), c, r), r, c, blendMode = BlendMode.Plus)
        }
        edges.forEachIndexed { e, slices ->
            clipPath(clips[e]) {
                // Koordinaten der Kante: x entlang der Kante, y nach innen.
                withTransform({
                    translate(if (e == 1 || e == 2) w else 0f, if (e >= 2) h else 0f)
                    rotate(e * 90f, Offset.Zero)
                    scale(1f, flip, Offset(0f, line + shift))
                }) {
                    slices.forEach { sl ->
                        var a = 0f
                        for (head in heads) a = max(a, pulseAlpha(sl.arc, head, trail, perimeter))
                        if (a < 0.004f || sl.x1 <= sl.x0) return@forEach // durchsichtig: nichts zeichnen
                        a *= s.alpha
                        val src = IntOffset(sl.srcX, sl.row * rowH)
                        val srcSize = IntSize(sl.srcW, rowH)
                        fun pass(height: Float, alpha: Float, tint: ColorFilter) {
                            val hh = height.roundToInt().coerceAtLeast(1)
                            drawImage(strip, src, srcSize, IntOffset(sl.x0, (line + shift - hh / 2f).roundToInt()), IntSize(sl.x1 - sl.x0, hh), alpha = alpha.coerceIn(0f, 1f), colorFilter = tint, blendMode = BlendMode.Plus)
                        }
                        pass(thick * glow, BOLT_GLOW_ALPHA * a, glowTint)
                        pass(thick, a, coreTint)
                    }
                }
            }
        }
    }
}

/**
 * Glitch: ruhige Bildzeilen am Rand plus wiederkehrende Störungen (je Stufe öfter und länger) mit Farbversatz rot/cyan,
 * verschobenen Zeilen und Randversatz; seit 1.27.0 zusätzlich viele kleine Störstreifen und kurze Mini-Störungen
 * zwischen den großen. Nur im oberen und unteren Teil und an den Seiten, die Mitte bleibt ruhig.
 */
private fun glitch(w: Float, h: Float, u: Float, band: Float, s: EffectStrength, level: Int, animate: Boolean): DrawScope.(Float) -> Unit {
    val period = 2.6f - 0.4f * (level - 1)
    val burst = 0.35f + 0.1f * (level - 1)
    val bars = effectCount(5, level)
    val small = effectCount(14, level)
    val lineGap = 3 * u
    val scan = Color.White.copy(alpha = 0.06f * s.alpha)
    val zone = h * 0.24f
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

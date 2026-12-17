/*
 * Effekt Wellen.
 */
package de.oscar.tagesplan.global.ui.effects

import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import de.oscar.tagesplan.global.logik.EffectNoise.WAVE_LENGTH_DP
import de.oscar.tagesplan.global.logik.EffectNoise.WAVE_LENGTH_OLD_DP
import de.oscar.tagesplan.global.logik.EffectNoise.loopNoise
import de.oscar.tagesplan.global.logik.EffectNoise.noise1
import de.oscar.tagesplan.global.logik.EffectNoise.waveCount
import de.oscar.tagesplan.global.logik.EffectStrength
import kotlin.math.max
import kotlin.math.pow
import kotlin.math.sin

/**
 * Wellen (hieß bis 1.24 „Flammen“), rundherum: fünf weiche Schichten (hinten hoch und dunkel, vorne niedrig und hell),
 * Kontur aus überlagertem Rauschen und Sinuswellen; Verlauf hell am Rand → dunkel an der Spitze, Saum als Leuchten,
 * feine Schaumlinien auf den vorderen Kämmen. Ohne Naht über den Umfang (loopNoise, ganzzahlige Wellenzahl), Ecken auf Gehrung.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param u Größe eines dp in px
 * @param height Höhe
 * @param s Stärke der Stufe
 * @param accent Akzentfarbe
 * @return Zeichenfunktion je Bildzeit
 */
internal fun waves(w: Float, h: Float, u: Float, height: Float, s: EffectStrength, accent: Color): DrawScope.(Float) -> Unit {
    val dark = lerp(accent, Color.Black, 0.5f)
    val light = lerp(accent, Color.White, 0.7f)
    val perimeter = 2 * (w + h)
    /**
     * Eine Wellenschicht.
     *
     * @property scale Vergrößerungsfaktor der Linien
     * @property waves Anzahl Wellenberge
     * @property speed Tempo
     * @property seed Startwert, damit der Zufall wiederholbar ist
     * @property alpha Deckkraft (0 bis 1)
     * @property tip Breite der Pfeilspitze in px
     * @property core Deckkraft bzw. Farbe des Kerns
     * @property foam Stärke der Schaumlinie
     */
    class Layer(val scale: Float, val waves: Int, val speed: Float, val seed: Int, val alpha: Float, val tip: Color, val core: Color, val foam: Boolean)
    // Wellenlänge zentral (WAVE_LENGTH_DP), in allen Stufen gleich; ganzzahlige Anzahl je Schicht, damit sich die Kontur schließt.
    /**
     * Anzahl Wellenberge dieser Schicht.
     *
     * @param f Faktor der Wellenlänge
     * @return Anzahl
     */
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
            /**
             * Wellenhöhe an einer Stelle des Rands.
             *
             * @param arc Bogenlänge auf dem Rand
             * @return Höhe in px
             */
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

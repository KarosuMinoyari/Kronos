/*
 * Einstieg für die Sperrbildschirm-Effekte.
 */
package de.oscar.tagesplan.global.ui.effects

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Paint
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.drawIntoCanvas
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.res.imageResource
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.R
import de.oscar.tagesplan.global.logik.BoltMath.effectFps
import de.oscar.tagesplan.global.logik.EffectLook.EFFECT_LAYER_FADE
import de.oscar.tagesplan.global.logik.EffectLook.effectAlpha
import de.oscar.tagesplan.global.logik.EffectLook.effectBand
import de.oscar.tagesplan.global.logik.EffectLook.effectDepth
import de.oscar.tagesplan.global.logik.EffectLook.effectLayers
import de.oscar.tagesplan.global.logik.EffectLook.effectStrength
import de.oscar.tagesplan.global.logik.EffectLook.flameHeight
import de.oscar.tagesplan.global.logik.LockEffect
import de.oscar.tagesplan.global.ui.DefaultCardAccent
import de.oscar.tagesplan.global.ui.ticker
import kotlin.math.PI

/** Die Effektzeit läuft stündlich neu an, damit Float-Werte genau bleiben */
private const val FX_CYCLE_MS = 3_600_000L

private const val STILL_TIME = 2.05f // Standbild (Bewegung aus, Shop-Liste)

/** Voller Kreis im Bogenmaß */
internal const val TAU = 2 * PI.toFloat()

/** Ab diesem Anteil der Reichweite blendet jeder Effekt zur Mitte hin aus (weich, ohne harte Kante). */
internal const val FADE_FROM = 0.4f

/**
 * Effekt auf der Sperrbildschirm-Karte (und Shop-Vorschau). Seit 1.26.0 über dem Inhalt und unter dem Rahmen: diesen
 * Modifier nach [cardFrame] setzen. [bleed] = Abstand bis zum Bildschirmrand (sichere Fläche), so reicht der Effekt
 * bis ganz an den Rand. Jeder Effekt wird zur Mitte hin weich ausgeblendet (Maske), die Mitte bleibt frei.
 * Bewegt sich nur, solange [animate] (Karte sichtbar und Bewegung an), höchstens 30 Bilder/s. [level] 1..3: Deckkraft,
 * Tiefe, Anzahl. [accent] = gewählte Rahmenfarbe. [scale] verkleinert Sprites und Linien in kleinen Vorschauen.
 * Texturen liegen in der APK (kein Netz).
 *
 * @param effect Sperrbildschirm-Effekt
 * @param level Stufe (1 bis 3)
 * @param animate true = bewegt zeichnen
 * @param fps Bilder pro Sekunde
 * @param accent Akzentfarbe
 * @param scale Vergrößerungsfaktor der Linien
 * @param bleed Überstand bis zum Bildschirmrand
 * @return Modifier mit Effekt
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
    /**
     * Ob der Effekt eines der genannten ist.
     *
     * @param e zu prüfender Effekt
     * @return true bei Treffer
     */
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
        /**
         * Fertig aufgebaute Schicht.
         *
         * @property inset Abstand vom Rand
         * @property lw Breite der Schicht in px
         * @property lh Höhe der Schicht in px
         * @property speed Tempo
         * @property phase Phasenversatz der Animation
         * @property draw zeichnet die Schicht
         */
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

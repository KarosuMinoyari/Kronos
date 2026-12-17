/*
 * Zeichnet den Übergang beim Blockwechsel.
 */
package de.oscar.tagesplan.tagesplan.ui

import android.os.SystemClock
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.ClipOp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.ContentDrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.drawscope.clipRect
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.drawscope.translate
import androidx.compose.ui.graphics.layer.GraphicsLayer
import androidx.compose.ui.graphics.layer.drawLayer
import androidx.compose.ui.graphics.rememberGraphicsLayer
import androidx.compose.ui.platform.LocalContext
import de.oscar.tagesplan.global.daten.ViewStore
import de.oscar.tagesplan.global.logik.SwapStyle
import de.oscar.tagesplan.global.logik.Transitions.SWAP_MS
import de.oscar.tagesplan.global.logik.Transitions.blockSwapProgress
import de.oscar.tagesplan.global.logik.Transitions.stripeProgress
import de.oscar.tagesplan.global.ui.ticker
import kotlin.math.hypot

/**
 * Übergang beim Blockwechsel über die ganze Fläche: Das letzte Bild des alten Blocks wird festgehalten und mit dem
 * Stil der Phase bzw. der Optionen (sonst Zufall) über den neuen Block gelegt, [SWAP_MS] Ease-in-out im Takt von [fps].
 * Ohne [animate] (Bewegung aus, App mitten im Block geöffnet) sofort der neue Stand; das erste Erscheinen nie animiert.
 * [key] = der aktuelle Block, [title] und [seed] bestimmen den Stil.
 *
 * @param key wechselt er, läuft der Übergang
 * @param title Titel
 * @param seed Startwert, damit der Zufall wiederholbar ist
 * @param animate true = bewegt zeichnen
 * @param fps Bilder pro Sekunde
 * @param accent Akzentfarbe
 * @return Modifier mit Übergang
 */
@Composable
internal fun Modifier.blockTransition(key: Any, title: String, seed: Long, animate: Boolean, fps: Int, accent: Color): Modifier {
    val context = LocalContext.current
    val layerA = rememberGraphicsLayer()
    val layerB = rememberGraphicsLayer()
    val h = remember { SwapHolder(key) }
    var frame by remember { mutableLongStateOf(0L) }
    if (key != h.key) {
        h.key = key
        if (animate) {
            // Die Ebene, in die zuletzt gezeichnet wurde, hält das alte Bild; ab jetzt in die andere aufnehmen.
            h.snapshot = if (h.recordIndex == 0) layerA else layerB
            h.recordIndex = 1 - h.recordIndex
            h.startedAt = SystemClock.uptimeMillis()
            h.style = ViewStore(context).swapStyleFor(title, seed)
            h.running = true
        } else {
            h.running = false
            h.snapshot = null
        }
    }
    LaunchedEffect(h.startedAt, h.running) {
        if (!h.running) return@LaunchedEffect
        try {
            ticker(fps) { now ->
                frame = now
                now - h.startedAt < SWAP_MS
            }
        } finally {
            h.running = false
            h.snapshot = null
            frame = SystemClock.uptimeMillis()
        }
    }
    return drawWithContent {
        val snap = h.snapshot
        if (h.running && snap != null) {
            drawSwap(h.style, blockSwapProgress((frame - h.startedAt).coerceAtLeast(0)), snap, accent)
        } else {
            val layer = if (h.recordIndex == 0) layerA else layerB
            layer.record { this@drawWithContent.drawContent() }
            drawLayer(layer)
        }
    }
}

/**
 * Zustand zwischen zwei Blöcken.
 *
 * @property key zuletzt gezeigter Schlüssel
 */
private class SwapHolder(var key: Any?) {
    var startedAt = 0L
    var running = false
    var snapshot: GraphicsLayer? = null
    var recordIndex = 0
    var style = SwapStyle.Fade
}

/**
 * Neuer Block (drawContent) und altes Bild ([old]) je nach Stil; [p] 0..1 bereits geglättet.
 *
 * @param style Art des Übergangs
 * @param p Fortschritt (0 bis 1)
 * @param old festgehaltenes Bild des alten Blocks
 * @param accent Akzentfarbe
 */
private fun ContentDrawScope.drawSwap(style: SwapStyle, p: Float, old: GraphicsLayer, accent: Color) {
    val w = size.width
    val h = size.height
    val line = 1.5f * density
    clipRect {
        when (style) {
            SwapStyle.Fade -> {
                this@drawSwap.drawContent()
                old.alpha = 1f - p
                drawLayer(old)
            }
            SwapStyle.SlideUp -> {
                translate(top = -h * p) { old.alpha = 1f; drawLayer(old) }
                translate(top = h * (1f - p)) { this@drawSwap.drawContent() }
            }
            SwapStyle.Wipe -> {
                this@drawSwap.drawContent()
                val x = w * p
                clipRect(left = x) { old.alpha = 1f; drawLayer(old) }
                drawLine(accent, Offset(x, 0f), Offset(x, h), strokeWidth = line)
            }
            SwapStyle.Zoom -> {
                scale(0.92f + 0.08f * p) { this@drawSwap.drawContent() }
                scale(1f + 0.12f * p) { old.alpha = 1f - p; drawLayer(old) }
            }
            SwapStyle.Circle -> {
                // Kreis öffnet sich vom unteren linken Rand (wo die Sanduhr ausläuft) zum neuen Block.
                this@drawSwap.drawContent()
                val origin = Offset(0f, h)
                val r = hypot(w, h) * p
                val hole = Path().apply { addOval(androidx.compose.ui.geometry.Rect(origin, r)) }
                clipPath(hole, ClipOp.Difference) { old.alpha = 1f; drawLayer(old) }
                if (p in 0.001f..0.999f) drawCircle(accent, r, origin, style = Stroke(line))
            }
            SwapStyle.Stripes -> {
                this@drawSwap.drawContent()
                val n = 6
                old.alpha = 1f
                for (i in 0 until n) {
                    val s = stripeProgress(p, i, n)
                    val top = h * i / n
                    val bottom = h * (i + 1) / n
                    // Gerade Streifen ziehen nach rechts ab, ungerade nach links.
                    if (i % 2 == 0) clipRect(left = w * s, top = top, right = w, bottom = bottom) { drawLayer(old) }
                    else clipRect(left = 0f, top = top, right = w * (1f - s), bottom = bottom) { drawLayer(old) }
                }
            }
        }
    }
}

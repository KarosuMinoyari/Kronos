package de.oscar.tagesplan.ui

import android.os.SystemClock
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.logic.SWAP_MS
import de.oscar.tagesplan.logic.blockSwapProgress

/** Stand eines Blockwechsels: [previous] nur während des Übergangs, [progress] 0..1 (1 = fertig). */
internal class BlockSwap<T>(val current: T, val previous: T?, val progress: Float)

private class SwapHolder<T>(var shown: T) {
    var previous: T? = null
    var startedAt = 0L
}

/**
 * Weicher Wechsel, wenn sich [block] ändert: Ease-in-out in [SWAP_MS], gezeichnet im Takt von [fps].
 * Ohne [animate] (Bewegung aus, App mitten im Block geöffnet) sofort der neue Stand. Das erste Erscheinen hat nie einen Übergang.
 */
@Composable
internal fun <T> rememberBlockSwap(block: T, animate: Boolean, fps: Int): BlockSwap<T> {
    val h = remember { SwapHolder(block) }
    if (block != h.shown) {
        // Synchron beim Zeichnen des neuen Blocks, damit er nie kurz ohne Übergang aufblitzt.
        h.previous = h.shown.takeIf { animate }
        h.startedAt = SystemClock.uptimeMillis()
        h.shown = block
    }
    var frame by remember { mutableLongStateOf(0L) }
    val running = h.previous != null
    LaunchedEffect(h.startedAt, running) {
        if (!running) return@LaunchedEffect
        ticker(fps) { now ->
            frame = now
            now - h.startedAt < SWAP_MS
        }
        h.previous = null
        frame = SystemClock.uptimeMillis()
    }
    val previous = h.previous
    val progress = if (previous == null) 1f else blockSwapProgress((frame - h.startedAt).coerceAtLeast(0))
    return BlockSwap(h.shown, previous, progress)
}

/** Alter Inhalt blendet aus und gleitet nach oben, neuer blendet ein und kommt von unten. */
@Composable
internal fun <T> SwapBox(swap: BlockSwap<T>, modifier: Modifier = Modifier, content: @Composable (T) -> Unit) {
    Box(modifier) {
        val p = swap.progress
        swap.previous?.let { old ->
            Box(Modifier.graphicsLayer { alpha = 1f - p; translationY = -18.dp.toPx() * p }) { content(old) }
        }
        Box(Modifier.graphicsLayer { alpha = if (swap.previous == null) 1f else p; translationY = 18.dp.toPx() * (1f - p) }) { content(swap.current) }
    }
}

/*
 * Schieber „selber kochen“ oder „auswärts“.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.animation.core.Animatable
import androidx.compose.animation.core.LinearOutSlowInEasing
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.logik.MealTimes.SLIDE_GLOW_MS
import de.oscar.tagesplan.kueche.logik.MealTimes.SLIDE_HEIGHT_DP
import de.oscar.tagesplan.kueche.logik.MealTimes.SLIDE_KNOB_DP
import de.oscar.tagesplan.kueche.logik.MealTimes.slideChoice
import kotlinx.coroutines.launch

/** Leuchtfarbe des Schiebers */
private val Accent = BlockColors.Yellow

/** Breite der Bahn */
private const val TRACK_WIDTH_DP = 56

/**
 * Senkrechter Schieber mit Knopf in der Mitte: bis oben = selber kochen, bis unten = auswärts essen, sonst federt er
 * zurück. Bei der Wahl leuchtet der Knopf auf und das Leuchten wandert in das Wort, das sich einfärbt; danach [onChoice]
 * (true = auswärts). Gezeichnet wird nur beim Ziehen und während der Animation.
 *
 * @param meal Mahlzeit
 * @param motion true, wenn Bewegung erlaubt ist
 * @param onChoice wird mit der Wahl aufgerufen (true = auswärts)
 */
@Composable
fun MealSlider(meal: String, motion: Boolean, onChoice: (Boolean) -> Unit) {
    val scope = rememberCoroutineScope()
    val haptic = LocalHapticFeedback.current
    var pos by remember { mutableFloatStateOf(0f) } // -1 oben … 1 unten
    // Gewählte Richtung: true = auswärts, false = selbst kochen, null = noch offen
    var chosen by remember { mutableStateOf<Boolean?>(null) }
    val glow = remember { Animatable(0f) }
    val travel = with(LocalDensity.current) { (SLIDE_HEIGHT_DP - SLIDE_KNOB_DP).dp.toPx() / 2 }

    /**
     * Übernimmt die Wahl und färbt das Wort ein.
     *
     * @param away true = auswärts gegessen
     */
    fun choose(away: Boolean) {
        if (chosen != null) return
        chosen = away
        pos = if (away) 1f else -1f
        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
        scope.launch {
            if (motion) glow.animateTo(1f, tween(SLIDE_GLOW_MS, easing = LinearOutSlowInEasing)) else glow.snapTo(1f)
            onChoice(away)
            chosen = null
            pos = 0f
            glow.snapTo(0f)
        }
    }

    /**
     * Farbe eines der beiden Wörter.
     *
     * @param away true = auswärts gegessen
     * @return Farbe
     */
    fun word(away: Boolean): Color = if (chosen == away) lerp(Ink.Secondary, Accent, glow.value) else Ink.Secondary

    Box(
        Modifier.fillMaxWidth().height(SLIDE_HEIGHT_DP.dp).semantics {
            contentDescription = "$meal: nach oben ziehen für Selber kochen, nach unten für Auswärts essen"
            customActions = listOf(
                CustomAccessibilityAction("Selber kochen") { choose(false); true },
                CustomAccessibilityAction("Auswärts essen") { choose(true); true },
            )
        },
    ) {
        Column(
            Modifier.fillMaxSize().padding(end = (TRACK_WIDTH_DP + 8).dp, top = 12.dp, bottom = 12.dp),
            verticalArrangement = Arrangement.SpaceBetween,
            horizontalAlignment = Alignment.End,
        ) {
            Text("SELBER KOCHEN", style = Type.Label, color = word(false), textAlign = TextAlign.End)
            Text("AUSWÄRTS ESSEN", style = Type.Label, color = word(true), textAlign = TextAlign.End)
        }
        Canvas(Modifier.fillMaxSize()) {
            val knob = SLIDE_KNOB_DP.dp.toPx() / 2
            val x = size.width - TRACK_WIDTH_DP.dp.toPx() / 2
            val y = size.height / 2 + pos * travel
            val width = knob * 2 + 4.dp.toPx()
            drawRoundRect(Ink.Track, Offset(x - width / 2, 0f), Size(width, size.height), CornerRadius(width / 2))
            val g = glow.value
            if (chosen != null) {
                // Leuchten am Knopf, das als weicher Fleck zum gewählten Wort hinüberläuft und dort verblasst.
                val at = Offset(x - g * 96.dp.toPx(), if (chosen == true) size.height - 20.dp.toPx() else 20.dp.toPx())
                drawCircle(Accent.copy(alpha = 0.45f * (1f - g)), knob * (1f + g), Offset(x, y))
                drawCircle(Accent.copy(alpha = 0.35f * (1f - g * g)), knob * 0.8f, at)
            }
            drawCircle(if (chosen != null) Accent else Ink.Primary, knob, Offset(x, y))
            drawCircle(Ink.Background, knob * 0.35f, Offset(x, y))
        }
        // Greiffläche nur auf der Bahn, damit daneben weiter gescrollt bzw. gewischt wird.
        Box(
            Modifier.align(Alignment.CenterEnd).width(TRACK_WIDTH_DP.dp).height(SLIDE_HEIGHT_DP.dp).draggable(
                orientation = Orientation.Vertical,
                enabled = chosen == null,
                state = rememberDraggableState { pos = (pos + it / travel).coerceIn(-1f, 1f) },
                onDragStopped = {
                    val away = slideChoice(pos)
                    if (away != null) choose(away)
                    else scope.launch { animate(pos, 0f, animationSpec = spring(Spring.DampingRatioMediumBouncy)) { v, _ -> pos = v } }
                },
            ),
        )
    }
}

/*
 * Oberfläche der Sperrbildschirm-Karte (auch als Vorschau im Shop).
 */
package de.oscar.tagesplan.lock

import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.systemGestureExclusion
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
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.ViewStore
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevel
import de.oscar.tagesplan.global.logik.EffectLook.barInset
import de.oscar.tagesplan.global.logik.Evening
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_BAR_GAP_DP
import de.oscar.tagesplan.global.logik.FrameLevels.frameDepthDp
import de.oscar.tagesplan.global.logik.LockEffect
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanClock.planStatusAt
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import de.oscar.tagesplan.global.logik.ShopOptions.DefaultFps
import de.oscar.tagesplan.global.logik.SwipeDismiss.swipeTarget
import de.oscar.tagesplan.global.logik.Transitions.freshSwitch
import de.oscar.tagesplan.global.ui.ActivityTitle
import de.oscar.tagesplan.global.ui.CardPaint
import de.oscar.tagesplan.global.ui.DrainingBar
import de.oscar.tagesplan.global.ui.DrainingBarWidth
import de.oscar.tagesplan.global.ui.EveningChips
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.backdrop
import de.oscar.tagesplan.global.ui.cardFrame
import de.oscar.tagesplan.global.ui.countdown
import de.oscar.tagesplan.global.ui.effects.lockEffect
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.ui.MealCheck
import de.oscar.tagesplan.kueche.ui.MealPlates
import de.oscar.tagesplan.kueche.ui.MealUi
import de.oscar.tagesplan.quests.ui.NightPanel
import de.oscar.tagesplan.quests.ui.NightRating
import de.oscar.tagesplan.tagesplan.ui.blockTransition
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/** Datum unter der Uhrzeit */
private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/**
 * Die Karte über dem Sperrbildschirm mit Uhrzeit, Block, Restzeit und Rahmen.
 *
 * @param now aktueller Zeitpunkt
 * @param plan Blöcke des Tagesplans
 * @param frameId Shop-ID des Kartenrahmens
 * @param paint Rahmenfarbe
 * @param motion true, wenn Bewegung erlaubt ist
 * @param fps Bilder pro Sekunde
 * @param backgroundId Shop-ID des Hintergrunds, null = keiner
 * @param backgroundLevel Stufe des Hintergrunds
 * @param frameLevel Stufe des Kartenrahmens
 * @param effect Sperrbildschirm-Effekt
 * @param effectLevel Stufe des Effekts
 * @param onDismiss wird beim Wegwischen aufgerufen
 * @param evening Abend-Wahl des Tages
 * @param eveningChoice gewählte Abend-Variante
 * @param onEvening wird mit der gewählten Variante aufgerufen
 * @param meals Zustand der Essens-Eingabe, null = keine Teller
 * @param night Nacht-Rating, null = keines
 * @param footer Fußzeile der Karte
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
internal fun LockCard(
    now: LocalDateTime,
    plan: List<PlanBlock>,
    frameId: String,
    paint: CardPaint,
    motion: Boolean,
    fps: Int = DefaultFps,
    backgroundId: String? = null,
    backgroundLevel: Int = 1,
    frameLevel: Int = 1,
    effect: LockEffect? = null,
    effectLevel: Int = 1,
    onDismiss: () -> Unit,
    evening: Evening? = null,
    eveningChoice: String? = null,
    onEvening: (String) -> Unit = {},
    meals: MealUi? = null,
    night: NightRating? = null,
    footer: @Composable () -> Unit = { Label("←  Zur Seite wischen  →") },
) {
    val status = planStatusAt(now.toLocalTime(), plan)
    // Blockwechsel: Übergang über die ganze Karte (Stil je Phase, fest oder Zufall), nur beim echten Wechsel.
    val swapAnimate = motion && freshSwitch(status.current.start, now.toLocalTime())
    val block = status.current
    val scope = rememberCoroutineScope()
    val density = LocalDensity.current
    val flingVelocity = with(density) { 400.dp.toPx() } // px/s: schon ein kurzer, schneller Wisch schließt
    val exclusionHalf = with(density) { 100.dp.toPx() }
    var offsetX by remember { mutableFloatStateOf(0f) }
    // Laufende Zurückfeder-Animation
    var settle by remember { mutableStateOf<Job?>(null) }
    // true = Karte fliegt hinaus, weitere Gesten zählen nicht
    var leaving by remember { mutableStateOf(false) }
    // Schließen-Geste (Optionen → Sperrbildschirm): nach oben oder zur Seite; je Komposition gelesen, die Wahl gilt sofort.
    val swipeUp = ViewStore(LocalContext.current).lockSwipeUp

    // Die ganze Fläche ist die Wischfläche; das Fenster dahinter ist durchsichtig, beim Wischen erscheint der Sperrbildschirm.
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Android nimmt höchstens 200 dp je Rand von der Zurück-Geste aus: ein Band in der Mitte, wo der Daumen meist wischt.
            .systemGestureExclusion { c -> Rect(0f, c.size.height / 2f - exclusionHalf, c.size.width.toFloat(), c.size.height / 2f + exclusionHalf) }
            .semantics { customActions = listOf(CustomAccessibilityAction("Schließen") { onDismiss(); true }) },
    ) {
        val width = with(density) { maxWidth.toPx() }
        val extent = if (swipeUp) with(density) { maxHeight.toPx() } else width
        // Sanduhr bei aktivem Effekt innerhalb des Effektrahmens (fester Platz je Stufe, weich animiert beim Wechsel).
        val safe = WindowInsets.safeDrawing.asPaddingValues()
        val screenW = maxWidth.value
        val screenH = maxHeight.value
        /**
         * Abstand der Sanduhr vom Rand, passend zum Effektrahmen.
         *
         * @param base Grundwert
         * @param edge Kante (0 oben, 1 rechts, 2 unten, 3 links)
         * @return Abstand in dp
         */
        fun inset(base: Float, edge: Dp) = barInset(effect, effectLevel, screenW, screenH, edge.value, base).dp
        val barStart by animateDpAsState(inset(maxOf(10f, frameDepthDp(frameLevel) + FRAME_BAR_GAP_DP), safe.calculateLeftPadding(LayoutDirection.Ltr)), tween(600), label = "barStart")
        val barTop by animateDpAsState(inset(24f, safe.calculateTopPadding()), tween(600), label = "barTop")
        val barBottom by animateDpAsState(inset(24f, safe.calculateBottomPadding()), tween(600), label = "barBottom")
        val textStart = barStart + DrainingBarWidth + 22.dp
        // Uhrzeit (5 Mono-Ziffern ≈ 2,9 em) schrumpft, falls der Text wegen eingerückter Leiste schmaler wird.
        val textWidth = maxWidth - safe.calculateLeftPadding(LayoutDirection.Ltr) - safe.calculateRightPadding(LayoutDirection.Ltr) - textStart - 28.dp
        val clockSize = minOf(76f, textWidth.value / 2.9f).sp
        Box(
            Modifier
                .fillMaxSize()
                .draggable(
                    orientation = if (swipeUp) Orientation.Vertical else Orientation.Horizontal,
                    enabled = !leaving,
                    state = rememberDraggableState { offsetX = if (swipeUp) (offsetX + it).coerceAtMost(0f) else offsetX + it },
                    onDragStarted = { settle?.cancel() }, // Zurückfedern abbrechen, Karte sofort wieder greifen
                    onDragStopped = { velocity ->
                        val target = swipeTarget(offsetX, velocity, extent, flingVelocity).let { if (swipeUp && it > 0) 0 else it }
                        if (target != 0) leaving = true
                        settle = scope.launch {
                            val spec = if (target == 0) spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium)
                            else spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                            animate(offsetX, target * extent, velocity, spec) { v, _ -> offsetX = v }
                            if (target != 0) onDismiss()
                        }
                    },
                )
                .graphicsLayer {
                    if (swipeUp) translationY = offsetX else translationX = offsetX
                    alpha = 1f - (abs(offsetX) / extent).coerceIn(0f, 1f) * 0.6f
                }
                .blockTransition(block, block.title, now.toLocalDate().toEpochDay() * DAY_MINUTES + minuteOf(block.start), swapAnimate, fps, paint.accent)
                .background(Ink.Background)
                // Gedimmter Hintergrund über die ganze Fläche, hinter Rahmen und Text.
                .backdrop(backgroundId, paint.accent, motion, fps, level = backgroundLevel)
                .safeDrawingPadding()
                // Gewählter Rahmen in der Rahmenfarbe (fest, nicht die Blockfarbe), knapp innerhalb der sicheren Fläche; Sanduhr liegt innen.
                .cardFrame(frameId, paint, motion, fps, rebuildKey = block.start, level = frameLevel),
        ) {
            // Reihenfolge: Text, darüber der Effekt (reicht bis an den Bildschirmrand, blendet zur Mitte aus), darüber die
            // Sanduhr, ganz oben der Rahmen (cardFrame zeichnet über seinem Inhalt).
            Box(Modifier.fillMaxSize().lockEffect(effect, effectLevel, motion, fps, paint.accent, bleed = safe)) {
            Column(Modifier.fillMaxSize().padding(start = textStart, end = 28.dp, top = 20.dp, bottom = 24.dp)) {
                Text(formatClock(now.toLocalTime()), style = Type.Countdown.copy(fontSize = clockSize), color = Ink.Primary, maxLines = 1, softWrap = false)
                // Teller neben dem Datum; passt es nicht in eine Zeile, rutschen sie darunter.
                FlowRow(horizontalArrangement = Arrangement.spacedBy(14.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
                    Box(Modifier.align(Alignment.CenterVertically)) { Label(now.format(DATE_FORMAT), color = Ink.Secondary) }
                    meals?.let { Box(Modifier.align(Alignment.CenterVertically)) { MealPlates(it, now, size = 18.dp) } }
                }

                Spacer(Modifier.weight(1f))

                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(paint.accent))
                    Spacer(Modifier.width(10.dp))
                    Label("Jetzt · seit ${formatClock(block.start)}")
                }
                Spacer(Modifier.height(18.dp))
                ActivityTitle(block.title)
                Spacer(Modifier.height(28.dp))
                Label("Restzeit")
                Spacer(Modifier.height(6.dp))
                Text(countdown(status.remaining), style = Type.Countdown, color = paint.accent)
                // Abend-Wahl nur vor „ab“; danach zeigt die Karte nur noch die gewählte Variante (steckt im Plan).
                evening?.takeIf { minuteOf(now.toLocalTime()) < it.fromMin }?.let { EveningChips(it, eveningChoice, onEvening) }
                if (night != null) {
                    Spacer(Modifier.height(20.dp))
                    NightPanel(night)
                    meals?.let { MealCheck(it, now, plan, motion, plates = false, snackOnly = true) }
                } else meals?.let {
                    Spacer(Modifier.height(20.dp))
                    MealCheck(it, now, plan, motion, plates = false)
                }

                Spacer(Modifier.weight(1f))

                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
                Spacer(Modifier.height(18.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(paint.accent.copy(alpha = 0.45f)))
                    Spacer(Modifier.width(10.dp))
                    Label("Danach")
                    Spacer(Modifier.weight(1f))
                    Text(formatClock(status.next.start), style = Type.Clock, color = Ink.Secondary)
                }
                Spacer(Modifier.height(8.dp))
                Text(status.next.title, style = Type.NextTitle, color = Ink.Secondary)
                Spacer(Modifier.height(36.dp))
                Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                    footer()
                }
            }
            }
            // Sanduhr über dem Effekt: Restzeit in Rahmenfarbe, läuft von oben nach unten ab.
            DrainingBar(1f - status.progress, paint.accent, Modifier.padding(start = barStart, top = barTop, bottom = barBottom).fillMaxHeight(), paint.vertical)
        }
    }
}

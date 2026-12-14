package de.oscar.tagesplan.lock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.data.ShopStore
import de.oscar.tagesplan.logic.ShopState
import de.oscar.tagesplan.ui.ActivityTitle
import de.oscar.tagesplan.ui.CardPaint
import de.oscar.tagesplan.ui.backdrop
import de.oscar.tagesplan.ui.lockEffect
import de.oscar.tagesplan.logic.LockEffect
import de.oscar.tagesplan.data.RatingStore
import java.time.LocalDate
import de.oscar.tagesplan.ui.cardFrame
import de.oscar.tagesplan.ui.cardPaint
import de.oscar.tagesplan.logic.DefaultFps
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.planStatusAt
import de.oscar.tagesplan.logic.swipeTarget
import de.oscar.tagesplan.ui.DrainingBar
import de.oscar.tagesplan.ui.blockTransition
import de.oscar.tagesplan.logic.DAY_MINUTES
import de.oscar.tagesplan.logic.minuteOf
import de.oscar.tagesplan.logic.freshSwitch
import de.oscar.tagesplan.ui.Label
import de.oscar.tagesplan.ui.countdown
import de.oscar.tagesplan.ui.rememberNow
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.TagesplanTheme
import de.oscar.tagesplan.ui.theme.Type
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs

private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/** Karte über dem Sperrbildschirm. Entsperrt der Nutzer, schließt sie sich von selbst. */
class LockCardActivity : ComponentActivity() {
    private var shown by mutableStateOf(false)
    private var plan by mutableStateOf(DefaultPlan)
    private var shop by mutableStateOf(ShopState())
    private var effect by mutableStateOf<LockEffect?>(null)

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = finish()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        // Vollbild bis unter Status- und Navigationsleiste und in die Kamera-Aussparung; helle Symbole auf dunklem Grund.
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        ContextCompat.registerReceiver(this, unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            TagesplanTheme {
                LockCard(
                    rememberNow(shown), plan, shop.frameItem.id, cardPaint(shop.colorItem.id), motion = shown && shop.motion, fps = shop.fps,
                    backgroundId = shop.backgroundItem.id.takeIf { shop.backgroundOn }, onDismiss = ::finish,
                    effect = effect, effectLevel = effect?.let(shop::effectLevelOf) ?: 1,
                )
            }
        }
    }

    override fun onStart() {
        super.onStart()
        plan = PlanStore(this).forDay()
        shop = ShopStore(this).load()
        // Vortag(e) bewerten, falls die App seitdem nicht offen war; danach gilt der Effekt der aktuellen Streak.
        val ratings = RatingStore(this).apply { catchUp() }
        effect = shop.activeEffect(ratings.streak.count, LocalDate.now())
        shown = true
    }

    override fun onStop() {
        shown = false
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(unlockReceiver)
        super.onDestroy()
    }
}

@Composable
internal fun LockCard(
    now: LocalDateTime,
    plan: List<PlanBlock>,
    frameId: String,
    paint: CardPaint,
    motion: Boolean,
    fps: Int = DefaultFps,
    backgroundId: String? = null,
    effect: LockEffect? = null,
    effectLevel: Int = 1,
    onDismiss: () -> Unit,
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
    var settle by remember { mutableStateOf<Job?>(null) }
    var leaving by remember { mutableStateOf(false) }

    // Die ganze Fläche ist die Wischfläche; das Fenster dahinter ist durchsichtig, beim Wischen erscheint der Sperrbildschirm.
    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            // Android nimmt höchstens 200 dp je Rand von der Zurück-Geste aus: ein Band in der Mitte, wo der Daumen meist wischt.
            .systemGestureExclusion { c -> Rect(0f, c.size.height / 2f - exclusionHalf, c.size.width.toFloat(), c.size.height / 2f + exclusionHalf) }
            .semantics { customActions = listOf(CustomAccessibilityAction("Schließen") { onDismiss(); true }) },
    ) {
        val width = with(density) { maxWidth.toPx() }
        Row(
            Modifier
                .fillMaxSize()
                .draggable(
                    orientation = Orientation.Horizontal,
                    enabled = !leaving,
                    state = rememberDraggableState { offsetX += it },
                    onDragStarted = { settle?.cancel() }, // Zurückfedern abbrechen, Karte sofort wieder greifen
                    onDragStopped = { velocity ->
                        val target = swipeTarget(offsetX, velocity, width, flingVelocity)
                        if (target != 0) leaving = true
                        settle = scope.launch {
                            val spec = if (target == 0) spring(Spring.DampingRatioLowBouncy, Spring.StiffnessMedium)
                            else spring<Float>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
                            animate(offsetX, target * width, velocity, spec) { v, _ -> offsetX = v }
                            if (target != 0) onDismiss()
                        }
                    },
                )
                .graphicsLayer {
                    translationX = offsetX
                    alpha = 1f - (abs(offsetX) / width).coerceIn(0f, 1f) * 0.6f
                }
                .blockTransition(block, block.title, now.toLocalDate().toEpochDay() * DAY_MINUTES + minuteOf(block.start), swapAnimate, fps, paint.accent)
                .background(Ink.Background)
                // Gedimmter Hintergrund über die ganze Fläche, hinter Rahmen und Text.
                .backdrop(backgroundId, paint.accent, motion, fps)
                .safeDrawingPadding()
                // Gewählter Rahmen in der Rahmenfarbe (fest, nicht die Blockfarbe), knapp innerhalb der sicheren Fläche; Sanduhr liegt innen.
                .cardFrame(frameId, paint, motion, fps, rebuildKey = block.start)
                // Effekt über dem Inhalt, unter dem Rahmen; reicht bis an den Bildschirmrand und blendet zur Mitte aus.
                .lockEffect(effect, effectLevel, motion, fps, paint.accent, bleed = WindowInsets.safeDrawing.asPaddingValues()),
        ) {
            // Sanduhr am linken Rand über die ganze Höhe: Restzeit in Blockfarbe, läuft von oben nach unten ab.
            DrainingBar(1f - status.progress, paint.accent, Modifier.padding(start = 10.dp, top = 24.dp, bottom = 24.dp).fillMaxHeight(), paint.vertical)
            Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 28.dp, top = 20.dp, bottom = 24.dp)) {
                Text(formatClock(now.toLocalTime()), style = Type.Countdown.copy(fontSize = 76.sp), color = Ink.Primary)
                Label(now.format(DATE_FORMAT), color = Ink.Secondary)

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
    }
}

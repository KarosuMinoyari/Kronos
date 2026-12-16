package de.oscar.tagesplan.lock

import de.oscar.tagesplan.ui.MealPlates
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.Arrangement
import de.oscar.tagesplan.logic.nightAt
import de.oscar.tagesplan.ui.NightRating
import de.oscar.tagesplan.ui.NightPanel
import de.oscar.tagesplan.ui.MealCheck
import de.oscar.tagesplan.ui.MealSheet
import de.oscar.tagesplan.ui.MealUi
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
import androidx.activity.viewModels
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.snapshotFlow
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.ui.platform.LocalContext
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
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.LayoutDirection
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.alarm.EveningReminder
import de.oscar.tagesplan.logic.Evening
import de.oscar.tagesplan.ui.EveningChips
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.data.ViewStore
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
import de.oscar.tagesplan.ui.DrainingBarWidth
import de.oscar.tagesplan.logic.barInset
import de.oscar.tagesplan.logic.FRAME_BAR_GAP_DP
import de.oscar.tagesplan.logic.frameDepthDp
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
    private var backgroundLevel by mutableStateOf(1)
    private var evening by mutableStateOf<Evening?>(null)
    private var eveningChoice by mutableStateOf<String?>(null)
    private val meals: MealUi by viewModels()
    /** Entsperrt während einer offenen Eingabe (Galerie, Kamera): erst nach der Eingabe schließen, nicht mittendrin. */
    private var unlockedDuringInput = false

    private val unlockReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            if (meals.input.active) unlockedDuringInput = true else finish()
        }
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
                Box {
                val now = rememberNow(shown)
                // Nach dem Entsperren mitten in der Eingabe: ist sie fertig, schließt sich die Karte.
                LaunchedEffect(Unit) { snapshotFlow { meals.input.active }.collect { active -> if (!active && unlockedDuringInput) finish() } }
                // Nachts: vorläufiges Rating des Tages, neu gerechnet je Minute und nach jedem Öffnen.
                val night = remember(now, meals.version, plan) {
                    val ratings = RatingStore(this@LockCardActivity)
                    // Jede Nacht nach dem Plan ihres Datums (nach Mitternacht gilt noch die Schlafzeit des Vortags).
                    nightAt(PlanStore(this@LockCardActivity).days(), now)?.takeIf { ratings.nightOn }?.let { NightRating(it.day, it.since, ratings.rate(it.day), ratings.streak.count) }
                }
                // Ohne Küche keine Teller, kein Schieber, kein Snack-Knopf und kein leerer Platz dafür.
                val kitchenOn = remember(now) { KitchenStore(this@LockCardActivity).kitchenOn }
                LockCard(
                    now, plan, shop.frameItem.id, cardPaint(shop.colorItem.id), motion = shown && shop.motion, fps = shop.fps,
                    backgroundId = shop.backgroundItem.id.takeIf { shop.backgroundOn }, backgroundLevel = backgroundLevel, frameLevel = shop.frameLevelOf(shop.frameItem.id), onDismiss = ::finish,
                    effect = effect, effectLevel = effect?.let(shop::effectLevelOf) ?: 1,
                    evening = evening, eveningChoice = eveningChoice,
                    onEvening = { name ->
                        EveningReminder.choose(this@LockCardActivity, LocalDate.now(), name)
                        loadPlan()
                    },
                    meals = meals.takeIf { kitchenOn },
                    night = night,
                )
                MealSheet(meals)
                }
            }
        }
    }

    override fun onStart() {
        super.onStart()
        loadPlan()
        shop = ShopStore(this).load()
        // Vortag(e) bewerten, falls die App seitdem nicht offen war; die Stufe des Hintergrunds folgt der aktuellen Streak.
        val ratings = RatingStore(this).apply { catchUp() }
        effect = shop.activeEffect(LocalDate.now())
        backgroundLevel = de.oscar.tagesplan.logic.backgroundLevel(ratings.streak.count)
        shown = true
        meals.dropStale()
        meals.version++ // in der App Abgehaktes neu lesen
    }

    private fun loadPlan() {
        val plans = PlanStore(this)
        val today = LocalDate.now()
        plan = plans.forDay(today)
        evening = plans.week()?.dayOn(today)?.evening
        eveningChoice = plans.eveningChoice(today)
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
    var settle by remember { mutableStateOf<Job?>(null) }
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

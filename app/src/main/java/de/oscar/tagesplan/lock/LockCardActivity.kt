package de.oscar.tagesplan.lock

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.animation.core.Animatable
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.planStatusAt
import de.oscar.tagesplan.ui.DrainingBar
import de.oscar.tagesplan.ui.Label
import de.oscar.tagesplan.ui.countdown
import de.oscar.tagesplan.ui.rememberNow
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.TagesplanTheme
import de.oscar.tagesplan.ui.theme.Type
import kotlinx.coroutines.launch
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.abs
import kotlin.math.roundToInt

private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/** Karte über dem Sperrbildschirm. Entsperrt der Nutzer, schließt sie sich von selbst. */
class LockCardActivity : ComponentActivity() {
    private var shown by mutableStateOf(false)
    private var plan by mutableStateOf(DefaultPlan)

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
        enableEdgeToEdge()
        ContextCompat.registerReceiver(this, unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            TagesplanTheme {
                LockCard(rememberNow(shown), plan, onDismiss = ::finish)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        plan = PlanStore(this).load()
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
private fun LockCard(now: LocalDateTime, plan: List<PlanBlock>, onDismiss: () -> Unit) {
    val status = planStatusAt(now.toLocalTime(), plan)
    val block = status.current
    val scope = rememberCoroutineScope()
    val offset = remember { Animatable(0f) }

    BoxWithConstraints(
        Modifier
            .fillMaxSize()
            .background(Color.Black.copy(alpha = 0.5f))
            .safeDrawingPadding()
            .padding(horizontal = 20.dp, vertical = 28.dp),
    ) {
        val width = with(LocalDensity.current) { maxWidth.toPx() }

        // Uhrzeit oben links, wie ein eigener Sperrbildschirm.
        Column(Modifier.align(Alignment.TopStart).padding(horizontal = 8.dp)) {
            Text(formatClock(now.toLocalTime()), style = Type.Countdown.copy(fontSize = 76.sp), color = Ink.Primary)
            Label(now.format(DATE_FORMAT), color = Ink.Secondary)
        }

        Column(Modifier.align(Alignment.BottomCenter), horizontalAlignment = Alignment.CenterHorizontally) {
            Row(
                Modifier
                    .fillMaxWidth()
                    .offset { IntOffset(offset.value.roundToInt(), 0) }
                    .graphicsLayer { alpha = 1f - (abs(offset.value) / width).coerceIn(0f, 1f) }
                    .draggable(
                        orientation = Orientation.Horizontal,
                        state = rememberDraggableState { d -> scope.launch { offset.snapTo(offset.value + d) } },
                        onDragStopped = { velocity ->
                            if (abs(offset.value) > width * 0.3f || abs(velocity) > 1500f) {
                                offset.animateTo(if (offset.value + velocity >= 0) width else -width)
                                onDismiss()
                            } else {
                                offset.animateTo(0f)
                            }
                        },
                    )
                    .semantics { customActions = listOf(CustomAccessibilityAction("Schließen") { onDismiss(); true }) }
                    .background(Ink.Background.copy(alpha = 0.95f), RoundedCornerShape(24.dp))
                    .border(1.dp, Ink.Hairline, RoundedCornerShape(24.dp))
                    .height(IntrinsicSize.Min),
            ) {
                // Sanduhr am linken Rand der Karte: Restzeit in Blockfarbe, läuft von oben nach unten ab.
                DrainingBar(1f - status.progress, block.color, Modifier.padding(start = 14.dp, top = 22.dp, bottom = 22.dp).width(6.dp).fillMaxHeight())
                Column(Modifier.padding(start = 20.dp, end = 26.dp, top = 26.dp, bottom = 26.dp)) {
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label("Jetzt")
                        Spacer(Modifier.weight(1f))
                        Text("seit ${formatClock(block.start)}", style = Type.Clock, color = Ink.Tertiary)
                    }
                    Spacer(Modifier.height(12.dp))
                    Text(block.title, style = Type.Title.copy(fontSize = 46.sp), color = Ink.Primary)
                    Spacer(Modifier.height(18.dp))
                    Text(countdown(status.remaining), style = Type.Countdown, color = block.color)
                    Spacer(Modifier.height(26.dp))
                    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
                    Spacer(Modifier.height(18.dp))
                    Row(verticalAlignment = Alignment.CenterVertically) {
                        Label("Danach")
                        Spacer(Modifier.weight(1f))
                        Text(formatClock(status.next.start), style = Type.Clock, color = Ink.Secondary)
                    }
                    Spacer(Modifier.height(6.dp))
                    Text(status.next.title, style = Type.NextTitle, color = Ink.Secondary)
                }
            }
            Spacer(Modifier.height(16.dp))
            Label("Zur Seite wischen")
        }
    }
}

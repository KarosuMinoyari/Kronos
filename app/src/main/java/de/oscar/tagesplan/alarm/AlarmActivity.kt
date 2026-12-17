/*
 * Vollbild-Wecker über dem Sperrbildschirm.
 */
package de.oscar.tagesplan.alarm

import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.OnBackPressedCallback
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.WakeRules.SNOOZE_MINUTES
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.rememberNow
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.TagesplanTheme
import de.oscar.tagesplan.global.ui.theme.Type
import kotlinx.coroutines.delay

/** Vollbild-Wecker über dem Sperrbildschirm: große Uhrzeit, ein Knopf „Aufstehen“, danach kurz die Morgen-Wertung. */
class AlarmActivity : ComponentActivity() {
    /** Zusammenfassung der Morgen-Wertung; null = noch nicht gewertet */
    private var summary by mutableStateOf<String?>(null)
    /** true = „Aufstehen“ wurde gedrückt, jetzt wird nur noch die Wertung gezeigt */
    private var done by mutableStateOf(false)

    /**
     * Zeigt den Wecker über dem Sperrbildschirm und schaltet den Bildschirm ein.
     *
     * @param savedInstanceState gesicherter Zustand der Activity
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        // Zurück beendet das Klingeln nicht; dafür gibt es nur „Aufstehen“.
        onBackPressedDispatcher.addCallback(this, object : OnBackPressedCallback(true) {
            /** Zurück beendet nur die fertige Zusammenfassung, nie das Klingeln. */
            override fun handleOnBackPressed() { if (done) finish() }
        })
        val kind = intent.getStringExtra(EXTRA_KIND)?.let { runCatching { AlarmKind.valueOf(it) }.getOrNull() } ?: AlarmKind.Wake

        setContent {
            TagesplanTheme {
                val ringing by AlarmService.ringing.collectAsState()
                // Endet das Klingeln von selbst (nach einigen Minuten), schließt sich der Wecker.
                LaunchedEffect(ringing, done) { if (ringing == null && !done) { delay(1500); if (!done) finish() } }
                LaunchedEffect(done) { if (done) { delay(20_000); finish() } }
                AlarmScreen(kind, summary, done, repeats = Alarm.repeats(this), onWake = {
                    if (kind.countsAsWake()) summary = Alarm.wakeUp(this)
                    done = true
                    AlarmService.dismiss(this)
                }, onClose = ::finish)
            }
        }
    }

    /** Intent-Schlüssel der Activity. */
    companion object {
        const val EXTRA_KIND = "kind"
    }
}

/**
 * Oberfläche des Weckers.
 *
 * @param kind Art
 * @param summary Zusammenfassung des Morgens, null = keine
 * @param done true = bereits erledigt
 * @param repeats true = klingelt bis zum Frühstück wieder
 * @param onWake wird beim Knopf „Aufstehen“ aufgerufen
 * @param onClose wird beim Schließen aufgerufen
 */
@Composable
private fun AlarmScreen(kind: AlarmKind, summary: String?, done: Boolean, repeats: Boolean, onWake: () -> Unit, onClose: () -> Unit) {
    val now = rememberNow(true)
    val accent = BlockColors.Orange
    Box(
        Modifier
            .fillMaxSize()
            .background(Ink.Background)
            // Warmes Licht von unten, wie ein Sonnenaufgang: das einzige warme Element der App.
            .background(Brush.verticalGradient(0.45f to Color.Transparent, 1f to accent.copy(alpha = 0.16f)))
            .safeDrawingPadding()
            .padding(horizontal = 28.dp, vertical = 32.dp),
    ) {
        Column(Modifier.fillMaxSize()) {
            Label(
                when (kind) {
                    AlarmKind.Wake -> "Wecker"
                    AlarmKind.Repeat -> "Wecker · Frühstück noch offen"
                    AlarmKind.Test -> "Probe-Wecker"
                    AlarmKind.BlockEnd -> "Nap-Wecker"
                },
                color = accent,
            )
            Spacer(Modifier.height(18.dp))
            Text(formatClock(now.toLocalTime()), style = Type.Countdown.copy(fontSize = 96.sp), color = Ink.Primary)
            Spacer(Modifier.weight(1f))
            if (!done) {
                Text(
                    when (kind) { AlarmKind.Repeat -> "Erst wenn Frühstück abgehakt ist, hört der Wecker auf."; AlarmKind.BlockEnd -> "Block zu Ende."; else -> "Guten Morgen." },
                    style = Type.Hint,
                    color = Ink.Secondary,
                )
                Spacer(Modifier.height(24.dp))
                Box(
                    Modifier
                        .fillMaxWidth()
                        .height(96.dp)
                        .border(1.5.dp, accent, RoundedCornerShape(4.dp))
                        .background(accent.copy(alpha = 0.10f), RoundedCornerShape(4.dp))
                        .clickable(role = Role.Button, onClick = onWake),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("AUFSTEHEN", style = Type.NextTitle.copy(letterSpacing = 1.2.sp), color = Ink.Primary)
                }
            } else {
                summary?.lines()?.forEach { line ->
                    Text(line, style = Type.Hint, color = Ink.Primary)
                    Spacer(Modifier.height(6.dp))
                }
                if (kind.countsAsWake() && repeats) {
                    Spacer(Modifier.height(10.dp))
                    Text("Frühstück unter Heute oder auf der Karte abhaken, sonst klingelt es in $SNOOZE_MINUTES Minuten wieder.", style = Type.RowHint, color = Ink.Secondary)
                }
                Spacer(Modifier.height(24.dp))
                Box(
                    Modifier.fillMaxWidth().height(56.dp).border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp)).clickable(role = Role.Button, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) { Label("Schließen", color = Ink.Secondary) }
            }
        }
    }
}

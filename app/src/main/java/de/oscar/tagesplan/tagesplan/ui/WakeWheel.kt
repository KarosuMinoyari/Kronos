/*
 * Drehrad für die Weckzeit des nächsten Morgens.
 */
package de.oscar.tagesplan.tagesplan.ui

import androidx.compose.foundation.ExperimentalFoundationApi
import androidx.compose.foundation.gestures.snapping.rememberSnapFlingBehavior
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import kotlinx.coroutines.flow.distinctUntilChanged
import java.time.LocalTime

/** Höhe einer Zeile im Drehrad */
private val WheelRow = 44.dp

/**
 * Zeile „Wecker morgen“ mit zwei Drehrädern (Stunde, Minute). Beim Loslassen gilt die Zeit nur für den nächsten Morgen
 * ([Alarm.setWakeOnce]); die Standard-Weckzeit bleibt und gilt danach von selbst wieder. „Standard“ setzt sie sofort zurück.
 *
 * @param accent Farbe der gewählten Zeit
 */
@Composable
fun WakeWheel(accent: Color) {
    val context = LocalContext.current
    // Zähler: erhöht sich bei jeder Änderung, damit Standard und gewählte Zeit neu gelesen werden
    var version by remember { mutableIntStateOf(0) }
    val standard = remember(version) { Alarm.defaultWake(context)?.toLocalTime() } ?: return
    val planned = remember(version) { Alarm.plannedWake(context)?.toLocalTime() } ?: standard
    // Zähler: springt, wenn die Räder von außen (Standard) neu gestellt werden
    var reset by remember { mutableIntStateOf(0) }
    Column(Modifier.fillMaxWidth()) {
        Label("Wecker morgen")
        Spacer(Modifier.height(8.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Wheel(24, planned.hour, reset, accent, "Stunde") { h ->
                Alarm.setWakeOnce(context, LocalTime.of(h, Alarm.plannedWake(context)?.minute ?: planned.minute)); version++
            }
            Text(":", style = Type.Clock, color = Ink.Secondary)
            Wheel(60, planned.minute, reset, accent, "Minute") { m ->
                Alarm.setWakeOnce(context, LocalTime.of(Alarm.plannedWake(context)?.hour ?: planned.hour, m)); version++
            }
            Spacer(Modifier.width(20.dp))
            Column {
                Text(if (planned == standard) "Standard" else "Nur für morgen", style = Type.RowHint, color = if (planned == standard) Ink.Secondary else accent)
                if (planned != standard) {
                    TextAction("Zurück auf ${formatClock(standard)}", Ink.Secondary) {
                        Alarm.setWakeOnce(context, null)
                        reset++
                        version++
                    }
                }
            }
        }
    }
}

/**
 * Ein Drehrad mit [count] Werten (0 bis count-1), drei Zeilen sichtbar, die mittlere gilt. Rastet ein; meldet den Wert,
 * wenn das Rad zur Ruhe gekommen ist.
 *
 * @param count Anzahl der Werte
 * @param value gewählter Wert
 * @param reset ändert sich, wenn das Rad auf [value] zurückspringen soll
 * @param accent Farbe des gewählten Werts
 * @param description Beschreibung für Bedienhilfen
 * @param onSettled wird mit dem Wert aufgerufen, wenn das Rad stillsteht und sich der Wert geändert hat
 */
@OptIn(ExperimentalFoundationApi::class)
@Composable
private fun Wheel(count: Int, value: Int, reset: Int, accent: Color, description: String, onSettled: (Int) -> Unit) {
    val state = rememberLazyListState(initialFirstVisibleItemIndex = value)
    val density = LocalDensity.current
    val current by rememberUpdatedState(value)
    val rowPx = with(density) { WheelRow.toPx() }
    // Wert in der mittleren Zeile: Zeile 0 und count+1 sind leer, so steht der Wert k in Zeile k+1 (Mitte bei Start k).
    fun centered(): Int = (state.firstVisibleItemIndex + if (state.firstVisibleItemScrollOffset > rowPx / 2) 1 else 0).coerceIn(0, count - 1)
    LaunchedEffect(reset) { state.scrollToItem(value) }
    LaunchedEffect(state) {
        snapshotFlow { if (state.isScrollInProgress) -1 else centered() }
            .distinctUntilChanged()
            .collect { v -> if (v >= 0 && v != current) onSettled(v) }
    }
    // Der Wert in der Mitte wird beim Drehen laufend hervorgehoben.
    val shown = centered()
    Box(Modifier.width(72.dp).height(WheelRow * 3).semantics { contentDescription = "$description der Weckzeit" }) {
        LazyColumn(state = state, flingBehavior = rememberSnapFlingBehavior(state)) {
            items(count + 2) { i ->
                val v = i - 1
                Box(Modifier.fillMaxWidth().height(WheelRow), contentAlignment = Alignment.Center) {
                    if (v in 0 until count) {
                        Text(
                            "%02d".format(v), style = Type.Clock, textAlign = TextAlign.Center,
                            color = if (v == shown) accent else Ink.Tertiary,
                        )
                    }
                }
            }
        }
    }
}

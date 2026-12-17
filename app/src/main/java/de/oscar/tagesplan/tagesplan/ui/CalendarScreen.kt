/*
 * Tab Kalender.
 */
package de.oscar.tagesplan.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.CookBlocks.isCookBlock
import de.oscar.tagesplan.global.logik.DaySegment
import de.oscar.tagesplan.global.logik.PlanClock.daySegments
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/**
 * Der heutige Tag als Zeitleiste ([dayPlan]: Tagesplan plus Termine aus dem Wochenplan); Höhe der Zeilen folgt der Dauer.
 * „Bearbeiten“ öffnet den Baukasten für den Tagesplan [plan] (ohne Termine).
 *
 * @param now aktueller Zeitpunkt
 * @param plan Blöcke des Tagesplans
 * @param dayPlan Plan des heutigen Tages
 * @param onPlanChange wird mit dem geänderten Plan aufgerufen
 * @param cookHint Hinweis am Koch-Block
 * @param dayNote Notiz des Datums aus dem Wochenplan
 */
@Composable
fun CalendarScreen(now: LocalDateTime, plan: List<PlanBlock>, dayPlan: List<PlanBlock>, onPlanChange: (List<PlanBlock>) -> Unit, cookHint: String? = null, dayNote: String? = null) {
    var building by rememberSaveable { mutableStateOf(false) }
    if (building) {
        PlanBuilder(now, plan, onPlanChange, onDone = { building = false })
        return
    }
    val segments = daySegments(dayPlan)
    val nowSec = now.toLocalTime().toSecondOfDay()
    val currentIndex = segments.indexOfFirst { nowSec < it.endSec }
    // Startet einen Block vor dem aktuellen (Item 0 ist die Überschrift).
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentIndex.coerceAtLeast(0))

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 32.dp)) {
        item {
            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                Label("Heute")
                Spacer(Modifier.weight(1f))
                Box(Modifier.heightIn(min = 48.dp).clickable { building = true }.padding(start = 16.dp), contentAlignment = Alignment.CenterEnd) {
                    Label("Bearbeiten", color = Ink.Secondary)
                }
            }
            Spacer(Modifier.height(8.dp))
            Text(now.format(DATE_FORMAT), style = Type.NextTitle, color = Ink.Primary)
            // Notiz aus dem Wochenplan („daten“, z. B. „Prüfung“), nur wenn eine da ist.
            dayNote?.takeIf { it.isNotBlank() }?.let { Text(it, style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 4.dp)) }
            Spacer(Modifier.height(32.dp))
        }
        itemsIndexed(segments) { i, s ->
            val fill = when {
                i < currentIndex -> 1f
                i == currentIndex -> (nowSec - s.startSec).toFloat() / (s.endSec - s.startSec)
                else -> 0f
            }
            TimelineRow(s, fill, current = i == currentIndex, past = i < currentIndex, cookHint = cookHint?.takeIf { isCookBlock(s.block) })
        }
    }
}

/**
 * Eine Zeile der Zeitleiste.
 *
 * @param s Stück des Tages
 * @param fill Füllanteil (0 bis 1)
 * @param current true = läuft gerade
 * @param past true = schon vorbei
 * @param cookHint Hinweis am Koch-Block
 */
@Composable
private fun TimelineRow(s: DaySegment, fill: Float, current: Boolean, past: Boolean, cookHint: String? = null) {
    val hours = (s.endSec - s.startSec) / 3600f
    val color = s.block.color
    Row(Modifier.fillMaxWidth().height(maxOf(60f, 52f + hours * 22f).dp)) {
        Text(
            formatClock(LocalTime.ofSecondOfDay(s.startSec.toLong())),
            style = Type.Clock,
            color = if (current) Ink.Primary else Ink.Tertiary,
            modifier = Modifier.width(52.dp).padding(top = 3.dp),
        )
        // Spur: vergangener Teil in Blockfarbe, Rest dunkel; eckige Marke am Start.
        Box(Modifier.width(16.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.width(2.dp).fillMaxHeight().background(Ink.Hairline))
            Box(Modifier.width(2.dp).fillMaxHeight(fill.coerceIn(0f, 1f)).background(color.copy(alpha = if (past) 0.3f else 1f)))
            val mark = Modifier.offset(y = 5.dp).size(if (current) 10.dp else 8.dp)
            val shape = RoundedCornerShape(2.dp)
            Box(
                if (current) mark.background(color, shape)
                else mark.background(Ink.Background, shape).border(1.5.dp, color.copy(alpha = if (past) 0.35f else 1f), shape),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.padding(bottom = 16.dp)) {
            Text(s.block.title, style = Type.RowTitle, color = if (current) Ink.Primary else if (past) Ink.Tertiary else Ink.Secondary)
            s.block.hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
            cookHint?.let { Text(it, style = Type.RowHint, color = if (past) Ink.Tertiary else s.block.color) }
        }
    }
}

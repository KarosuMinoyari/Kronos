package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.logic.DaySegment
import de.oscar.tagesplan.logic.daySegments
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/** Der heutige Tag als Zeitleiste; Höhe der Zeilen folgt der Dauer der Blöcke. */
@Composable
fun CalendarScreen(now: LocalDateTime) {
    val segments = daySegments(DefaultPlan)
    val nowSec = now.toLocalTime().toSecondOfDay()
    val currentIndex = segments.indexOfFirst { nowSec < it.endSec }
    // Startet einen Block vor dem aktuellen (Item 0 ist die Überschrift).
    val listState = rememberLazyListState(initialFirstVisibleItemIndex = currentIndex.coerceAtLeast(0))

    LazyColumn(Modifier.fillMaxSize(), state = listState, contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 32.dp)) {
        item {
            Label("Heute")
            Spacer(Modifier.height(8.dp))
            Text(now.format(DATE_FORMAT), style = Type.NextTitle, color = Ink.Primary)
            Spacer(Modifier.height(32.dp))
        }
        itemsIndexed(segments) { i, s ->
            val fill = when {
                i < currentIndex -> 1f
                i == currentIndex -> (nowSec - s.startSec).toFloat() / (s.endSec - s.startSec)
                else -> 0f
            }
            TimelineRow(s, fill, current = i == currentIndex, past = i < currentIndex)
        }
    }
}

@Composable
private fun TimelineRow(s: DaySegment, fill: Float, current: Boolean, past: Boolean) {
    val hours = (s.endSec - s.startSec) / 3600f
    val titleColor = when {
        current -> Ink.Primary
        past -> Ink.Tertiary
        else -> Ink.Secondary
    }
    Row(Modifier.fillMaxWidth().height(maxOf(64f, 56f + hours * 22f).dp)) {
        Text(
            formatClock(LocalTime.ofSecondOfDay(s.startSec.toLong())),
            style = Type.Clock,
            color = if (current) Ink.Primary else Ink.Tertiary,
            modifier = Modifier.width(52.dp).padding(top = 3.dp),
        )
        // Linie: vergangener Teil in Blockfarbe, Rest als Haarlinie; Punkt am Start.
        Box(Modifier.width(20.dp).fillMaxHeight(), contentAlignment = Alignment.TopCenter) {
            Box(Modifier.width(2.dp).fillMaxHeight().background(Ink.Hairline))
            Box(Modifier.width(2.dp).fillMaxHeight(fill.coerceIn(0f, 1f)).background(s.block.color.copy(alpha = if (past) 0.35f else 1f)))
            val dot = Modifier.offset(y = 6.dp).size(if (current) 11.dp else 9.dp)
            Box(
                if (past) dot.background(Ink.Background, CircleShape).border(1.5.dp, s.block.color.copy(alpha = 0.45f), CircleShape)
                else dot.background(s.block.color, CircleShape),
            )
        }
        Spacer(Modifier.width(14.dp))
        Column(Modifier.padding(bottom = 16.dp)) {
            Text(s.block.title, style = Type.RowTitle, color = titleColor)
            s.block.hint?.let { Text(it, style = Type.RowHint, color = if (past) Ink.Tertiary else Ink.Secondary) }
        }
    }
}

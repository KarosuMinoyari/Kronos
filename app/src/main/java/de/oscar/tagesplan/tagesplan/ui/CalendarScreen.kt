/*
 * Tab Kalender: Tagesansicht als Zeitleiste; 3 Tage und Woche in MultiDayView.kt, der Baukasten in PlanBuilder.kt.
 * Pläne und Notizen anderer Tage gibt app/KronosApp.kt hinein.
 */
package de.oscar.tagesplan.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.ViewStore
import de.oscar.tagesplan.global.logik.CalendarRules.rangeLabel
import de.oscar.tagesplan.global.logik.CalendarRules.relativeDayLabel
import de.oscar.tagesplan.global.logik.CalendarRules.shownDays
import de.oscar.tagesplan.global.logik.CalendarRules.weekOf
import de.oscar.tagesplan.global.logik.CalendarSpan
import de.oscar.tagesplan.global.logik.CookBlocks.isCookBlock
import de.oscar.tagesplan.global.logik.DaySegment
import de.oscar.tagesplan.global.logik.PlanClock.daySegments
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.WEEKDAY_SHORT
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit
import java.util.Locale

/** Datum der Tagesansicht, außerhalb des laufenden Jahres mit Jahreszahl. */
private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)
/** Datum mit Jahr */
private val DATE_FORMAT_YEAR = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN)

/**
 * Kalender. Ansicht „Tag“: ein Tag als Zeitleiste (heute: [dayPlan]); andere Tage über die Wochenleiste Mo–So, ‹ ›
 * (eine Woche) oder seitliches Wischen (ein Tag). Ansicht „3 Tage“ und „Woche“: Spalten nebeneinander
 * ([MultiDayView]), Wischen und ‹ › springen um 3 bzw. 7 Tage, Antippen einer Spalte öffnet den Tag. „Bearbeiten“
 * öffnet den Baukasten für den Tagesplan [plan] (ohne Termine).
 *
 * @param now aktueller Zeitpunkt
 * @param plan Blöcke des Tagesplans
 * @param dayPlan Plan des heutigen Tages
 * @param onPlanChange wird mit dem geänderten Plan aufgerufen
 * @param cookHint Hinweis am Koch-Block (nur heute)
 * @param dayNote Notiz des heutigen Datums
 * @param planOn Plan eines anderen Datums
 * @param noteOn Notiz eines anderen Datums
 */
@Composable
fun CalendarScreen(
    now: LocalDateTime,
    plan: List<PlanBlock>,
    dayPlan: List<PlanBlock>,
    onPlanChange: (List<PlanBlock>) -> Unit,
    cookHint: String? = null,
    dayNote: String? = null,
    planOn: (LocalDate) -> List<PlanBlock> = { dayPlan },
    noteOn: (LocalDate) -> String? = { null },
) {
    // true = Baukasten offen
    var building by rememberSaveable { mutableStateOf(false) }
    if (building) {
        PlanBuilder(now, plan, onPlanChange, onDone = { building = false })
        return
    }
    val context = LocalContext.current
    val view = remember { ViewStore(context) }
    // Gewählte Ansicht
    var span by remember { mutableStateOf(view.calendarSpan) }
    val today = now.toLocalDate()
    // Abstand zu heute statt Datum: nach Mitternacht oder beim Zurückkommen zeigt 0 wieder „heute“.
    var offset by rememberSaveable { mutableLongStateOf(0L) }
    val date = today.plusDays(offset)
    val density = LocalDensity.current
    val swipe = with(density) { 72.dp.toPx() }
    val swipeModifier = Modifier.pointerInput(span) {
        var dx = 0f
        detectHorizontalDragGestures(
            onDragStart = { dx = 0f },
            onHorizontalDrag = { change, amount -> dx += amount; change.consume() },
            onDragEnd = {
                if (dx <= -swipe) offset += span.days
                if (dx >= swipe) offset -= span.days
            },
        )
    }
    val pickSpan: (CalendarSpan) -> Unit = { span = it; view.calendarSpan = it }

    if (span != CalendarSpan.Day) {
        val days = shownDays(date, span)
        val plans = remember(days, dayPlan, planOn, today) { days.map { if (it == today) dayPlan else planOn(it) } }
        Column(Modifier.fillMaxSize().then(swipeModifier)) {
            Column(Modifier.padding(start = 28.dp, end = 28.dp, top = 24.dp)) {
                CalendarTop(
                    label = if (today in days) "Heute" else relativeDayLabel(days.first(), today),
                    atToday = today in days,
                    onToday = { offset = 0 },
                    onEdit = { building = true },
                    span = span,
                    onSpan = pickSpan,
                )
                Spacer(Modifier.height(12.dp))
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(rangeLabel(days, today.year), style = Type.NextTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                    StripArrow("‹", "Zurück") { offset -= span.days }
                    StripArrow("›", "Weiter") { offset += span.days }
                }
            }
            MultiDayView(days, plans, now, hasNote = { !noteOn(it).isNullOrBlank() }) { d ->
                offset = ChronoUnit.DAYS.between(today, d)
                pickSpan(CalendarSpan.Day)
            }
        }
        return
    }

    val isToday = offset == 0L
    val shown = if (isToday) dayPlan else remember(date, planOn) { planOn(date) }
    val note = if (isToday) dayNote else noteOn(date)
    val segments = daySegments(shown)
    val nowSec = now.toLocalTime().toSecondOfDay()
    // Heute: laufender Block; vergangene Tage ganz vorbei, kommende noch offen.
    val currentIndex = when {
        isToday -> segments.indexOfFirst { nowSec < it.endSec }
        offset < 0 -> segments.size
        else -> -1
    }

    key(date) {
        // Heute startet die Liste beim aktuellen Block (Item 0 ist die Überschrift), andere Tage oben.
        val listState = rememberLazyListState(initialFirstVisibleItemIndex = if (isToday) currentIndex.coerceAtLeast(0) else 0)
        LazyColumn(
            Modifier.fillMaxSize().then(swipeModifier),
            state = listState,
            contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 32.dp),
        ) {
            item {
                CalendarTop(
                    label = relativeDayLabel(date, today),
                    atToday = isToday,
                    onToday = { offset = 0 },
                    onEdit = { building = true },
                    span = span,
                    onSpan = pickSpan,
                )
                Spacer(Modifier.height(12.dp))
                Text(date.format(if (date.year == today.year) DATE_FORMAT else DATE_FORMAT_YEAR), style = Type.NextTitle, color = Ink.Primary)
                // Notiz aus dem Wochenplan („daten“, z. B. „Prüfung“), nur wenn eine da ist.
                note?.takeIf { it.isNotBlank() }?.let { Text(it, style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 4.dp)) }
                Spacer(Modifier.height(20.dp))
                WeekStrip(date, today, hasNote = { !noteOn(it).isNullOrBlank() }, onPick = { offset = ChronoUnit.DAYS.between(today, it) })
                if (!isToday) {
                    Text("Bearbeiten ändert den normalen Tagesplan, nicht nur diesen Tag.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(top = 10.dp))
                }
                Spacer(Modifier.height(28.dp))
            }
            itemsIndexed(segments) { i, s ->
                val fill = when {
                    i < currentIndex -> 1f
                    i == currentIndex -> (nowSec - s.startSec).toFloat() / (s.endSec - s.startSec)
                    else -> 0f
                }
                TimelineRow(s, fill, current = i == currentIndex, past = i < currentIndex, cookHint = cookHint?.takeIf { isToday && isCookBlock(s.block) })
            }
        }
    }
}

/**
 * Kopf des Kalenders: Bezug zu heute, „Zu heute“ (nur wenn heute nicht zu sehen ist), „Bearbeiten“, Wahl der Ansicht.
 *
 * @param label Bezug zu heute
 * @param atToday true = heute ist zu sehen
 * @param onToday springt zu heute
 * @param onEdit öffnet den Baukasten
 * @param span gewählte Ansicht
 * @param onSpan wird mit der neuen Ansicht aufgerufen
 */
@Composable
private fun CalendarTop(label: String, atToday: Boolean, onToday: () -> Unit, onEdit: () -> Unit, span: CalendarSpan, onSpan: (CalendarSpan) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        Label(label, color = if (atToday) Ink.Tertiary else Ink.Secondary)
        if (!atToday) {
            Box(Modifier.heightIn(min = 48.dp).clickable(onClick = onToday).padding(horizontal = 16.dp), contentAlignment = Alignment.CenterStart) {
                Label("Zu heute", color = BlockColors.Cyan)
            }
        }
        Spacer(Modifier.weight(1f))
        Box(Modifier.heightIn(min = 48.dp).clickable(onClick = onEdit).padding(start = 16.dp), contentAlignment = Alignment.CenterEnd) {
            Label("Bearbeiten", color = Ink.Secondary)
        }
    }
    SortChips(CalendarSpan.entries, span, { it.label }, title = "Ansicht", onSelect = onSpan)
}

/**
 * Wochenleiste Mo–So um [date]: Kürzel, Tageszahl, Strich unter dem gewählten Tag, Punkt bei einer Notiz; ‹ und ›
 * springen eine Woche.
 *
 * @param date gewählter Tag
 * @param today heutiges Datum
 * @param hasNote ob ein Tag eine Notiz hat
 * @param onPick wird mit dem gewählten Tag aufgerufen
 */
@Composable
private fun WeekStrip(date: LocalDate, today: LocalDate, hasNote: (LocalDate) -> Boolean, onPick: (LocalDate) -> Unit) {
    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
        StripArrow("‹", "Woche zurück") { onPick(date.minusWeeks(1)) }
        weekOf(date).forEach { d ->
            val selected = d == date
            Column(
                Modifier.weight(1f).heightIn(min = 56.dp).selectable(selected, role = Role.Tab) { onPick(d) },
                horizontalAlignment = Alignment.CenterHorizontally,
                verticalArrangement = Arrangement.Center,
            ) {
                Label(WEEKDAY_SHORT[d.dayOfWeek.ordinal], color = if (d == today) Ink.Primary else Ink.Tertiary)
                Spacer(Modifier.height(4.dp))
                Text("${d.dayOfMonth}", style = Type.Clock, color = when {
                    selected -> Ink.Primary
                    d == today -> Ink.Secondary
                    else -> Ink.Tertiary
                })
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(18.dp).height(2.dp).background(if (selected) Ink.Primary else Color.Transparent))
                Spacer(Modifier.height(3.dp))
                Box(Modifier.size(4.dp).background(if (hasNote(d)) BlockColors.Cyan else Color.Transparent, RoundedCornerShape(1.dp)))
            }
        }
        StripArrow("›", "Woche vor") { onPick(date.plusWeeks(1)) }
    }
}

/**
 * Schmaler Pfeil zum Blättern.
 *
 * @param text Zeichen
 * @param description Text für Bedienungshilfen
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
internal fun StripArrow(text: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 28.dp, height = 56.dp).semantics { contentDescription = description }.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.RowTitle, color = Ink.Secondary)
    }
}

/**
 * Eine Zeile der Zeitleiste; ihre Höhe folgt der Dauer.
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

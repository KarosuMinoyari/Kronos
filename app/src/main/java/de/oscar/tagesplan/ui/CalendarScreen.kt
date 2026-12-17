package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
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
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.logic.DaySegment
import de.oscar.tagesplan.logic.daySegments
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.isCookBlock
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.temporal.ChronoUnit
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.remember
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import de.oscar.tagesplan.logic.WEEKDAY_SHORT
import de.oscar.tagesplan.logic.relativeDayLabel
import de.oscar.tagesplan.logic.weekOf
import de.oscar.tagesplan.ui.theme.BlockColors
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.em
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.data.ViewStore
import de.oscar.tagesplan.logic.CalendarSpan
import de.oscar.tagesplan.logic.rangeLabel
import de.oscar.tagesplan.logic.shownDays
import kotlin.math.roundToInt

private val DATE_FORMAT = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)
private val DATE_FORMAT_YEAR = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN)

/**
 * Kalender. Ansicht „Tag“: ein Tag als Zeitleiste, Höhe der Zeilen folgt der Dauer. Standard heute ([dayPlan]: Tagesplan
 * plus Termine aus dem Wochenplan). Andere Tage (seit 1.47.0): Wochenleiste Mo–So antippen, ‹ › eine Woche weiter,
 * seitlich wischen einen Tag weiter; [planOn] liefert ihren Plan (Datum vor Wochentag, Vorlage, Abend-Wahl), [noteOn]
 * die Notiz aus „daten“. Ansicht „3 Tage“ und „Woche“ (seit 1.51.0): die Tage als Spalten nebeneinander ([MultiDayView]),
 * wischen und ‹ › springen um 3 bzw. 7 Tage, Antippen einer Spalte öffnet den Tag. „Bearbeiten“ öffnet den Baukasten
 * für den Tagesplan [plan] (ohne Termine).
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
    var building by rememberSaveable { mutableStateOf(false) }
    if (building) {
        PlanBuilder(now, plan, onPlanChange, onDone = { building = false })
        return
    }
    val context = LocalContext.current
    val view = remember { ViewStore(context) }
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

/** Kopf des Kalenders: Bezug zu heute, „Zu heute“ (nur wenn heute nicht zu sehen ist), „Bearbeiten“, Wahl der Ansicht. */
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

private val HourHeight = 44.dp
private val HourGutter = 40.dp

/**
 * Mehrere Tage als Spalten nebeneinander, maßstäblich (eine Stunde = [HourHeight]): Kopf mit Wochentag und Datum
 * (heute hell, cyan Punkt bei einer Notiz), darunter der Tag von 00 bis 24 Uhr, die Jetzt-Linie in der Spalte von heute.
 * Vergangenes ist gedimmt, der laufende Block umrandet. Antippen einer Spalte öffnet diesen Tag ([onPick]).
 */
@Composable
private fun MultiDayView(days: List<LocalDate>, plans: List<List<PlanBlock>>, now: LocalDateTime, hasNote: (LocalDate) -> Boolean, onPick: (LocalDate) -> Unit) {
    val today = now.toLocalDate()
    val nowSec = now.toLocalTime().toSecondOfDay()
    val compact = days.size > 3
    val scroll = rememberScrollState()
    val hourPx = with(LocalDensity.current) { HourHeight.toPx() }
    LaunchedEffect(Unit) {
        // Heute im Bild: ab dem Anfang des laufenden Blocks (sein Name ist zu sehen), höchstens 1,5 Std vor jetzt.
        val running = plans.getOrNull(days.indexOf(today))?.let { p -> daySegments(p).firstOrNull { nowSec < it.endSec }?.startSec }
        val startHour = if (today in days) minOf(nowSec / 3600f - 1.5f, (running ?: nowSec) / 3600f - 0.25f) else 6f
        scroll.scrollTo((startHour.coerceAtLeast(0f) * hourPx).roundToInt())
    }
    Column(Modifier.fillMaxSize()) {
        Spacer(Modifier.height(16.dp))
        Row(Modifier.fillMaxWidth().padding(start = 16.dp + HourGutter, end = 12.dp)) {
            days.forEach { d ->
                Column(
                    Modifier.weight(1f).heightIn(min = 52.dp).clickable(role = Role.Tab) { onPick(d) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                    verticalArrangement = Arrangement.Center,
                ) {
                    Label(WEEKDAY_SHORT[d.dayOfWeek.ordinal], color = if (d == today) Ink.Primary else Ink.Tertiary)
                    Spacer(Modifier.height(4.dp))
                    Text("${d.dayOfMonth}", style = Type.Clock, color = if (d == today) Ink.Primary else Ink.Secondary)
                    Spacer(Modifier.height(4.dp))
                    Box(Modifier.width(18.dp).height(2.dp).background(if (d == today) Ink.Primary else Color.Transparent))
                    Spacer(Modifier.height(3.dp))
                    Box(Modifier.size(4.dp).background(if (hasNote(d)) BlockColors.Cyan else Color.Transparent, RoundedCornerShape(1.dp)))
                }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        Box(Modifier.weight(1f).fillMaxWidth().verticalScroll(scroll)) {
            Box(Modifier.fillMaxWidth().padding(start = 16.dp, end = 12.dp, top = 10.dp, bottom = 24.dp).height(HourHeight * 24)) {
                for (h in 0..24) {
                    val y = HourHeight * h
                    Box(Modifier.offset(y = y).padding(start = HourGutter).fillMaxWidth().height(1.dp).background(Ink.Hairline))
                    if (h < 24 && (!compact || h % 2 == 0)) {
                        Text("%02d".format(h), style = Type.Clock.copy(fontSize = 11.sp), color = Ink.Tertiary, modifier = Modifier.offset(y = y - 7.dp))
                    }
                }
                Row(Modifier.fillMaxSize().padding(start = HourGutter)) {
                    days.forEachIndexed { i, d ->
                        DayColumn(d, plans[i], today, nowSec, compact, Modifier.weight(1f).fillMaxHeight().clickable { onPick(d) })
                    }
                }
            }
        }
    }
}

/** Eine Spalte der Mehrtages-Ansicht: Blöcke als Kacheln in ihrer Farbe, Name so weit Platz ist. */
@Composable
private fun DayColumn(day: LocalDate, plan: List<PlanBlock>, today: LocalDate, nowSec: Int, compact: Boolean, modifier: Modifier) {
    // Silbentrennung statt Bruch mitten im Wort („Nach-mittag“ statt „Nachmi/ttag“) in schmalen Spalten.
    val title = Type.RowHint.copy(fontSize = if (compact) 10.sp else 12.sp, lineHeight = 1.15.em, hyphens = Hyphens.Auto, localeList = LocaleList("de-DE"))
    Box(modifier.padding(horizontal = 1.dp)) {
        daySegments(plan).forEach { s ->
            val past = day < today || (day == today && s.endSec <= nowSec)
            val current = day == today && nowSec in s.startSec until s.endSec
            val color = s.block.color
            val height = HourHeight * ((s.endSec - s.startSec) / 3600f)
            Row(
                Modifier
                    .offset(y = HourHeight * (s.startSec / 3600f))
                    .height(height)
                    .fillMaxWidth()
                    .padding(bottom = 1.dp)
                    .background(color.copy(alpha = if (past) 0.06f else 0.16f))
                    .then(if (current) Modifier.border(1.dp, color) else Modifier)
                    .clipToBounds(),
            ) {
                Box(Modifier.width(2.dp).fillMaxHeight().background(color.copy(alpha = if (past) 0.35f else 1f)))
                if (height >= 14.dp) {
                    Text(
                        s.block.title,
                        style = title,
                        color = when {
                            current -> Ink.Primary
                            past -> Ink.Tertiary
                            else -> Ink.Secondary
                        },
                        maxLines = ((height.value - 4f) / (if (compact) 12f else 14f)).toInt().coerceIn(1, 4),
                        overflow = TextOverflow.Ellipsis,
                        modifier = Modifier.padding(start = 4.dp, end = 2.dp, top = 2.dp),
                    )
                }
            }
        }
        if (day == today) {
            val y = HourHeight * (nowSec / 3600f)
            Box(Modifier.offset(y = y).fillMaxWidth().height(1.5.dp).background(Ink.Primary))
            Box(Modifier.offset(x = (-3).dp, y = y - 2.5.dp).size(6.dp).background(Ink.Primary))
        }
    }
}

/**
 * Wochenleiste Mo–So um [date]: Kürzel, Tageszahl, Strich unter dem gewählten Tag, heute hell, Punkt bei einer Notiz.
 * ‹ und › springen eine Woche.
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

@Composable
private fun StripArrow(text: String, description: String, onClick: () -> Unit) {
    Box(
        Modifier.size(width = 28.dp, height = 56.dp).semantics { contentDescription = description }.clickable(role = Role.Button, onClick = onClick),
        contentAlignment = Alignment.Center,
    ) {
        Text(text, style = Type.RowTitle, color = Ink.Secondary)
    }
}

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

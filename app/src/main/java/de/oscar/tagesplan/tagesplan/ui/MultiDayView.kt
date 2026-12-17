/*
 * Ansichten „3 Tage“ und „Woche“ des Kalenders (CalendarScreen.kt).
 */
package de.oscar.tagesplan.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.intl.LocaleList
import androidx.compose.ui.text.style.Hyphens
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.daySegments
import de.oscar.tagesplan.global.logik.WEEKDAY_SHORT
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDate
import java.time.LocalDateTime
import kotlin.math.roundToInt

/** Höhe einer Stunde in den Spalten. */
private val HourHeight = 44.dp

/** Breite der Stundenzahlen links. */
private val HourGutter = 40.dp

/**
 * Mehrere Tage als Spalten nebeneinander, maßstäblich: Kopf mit Wochentag und Datum (Punkt bei einer Notiz), darunter
 * 00 bis 24 Uhr mit der Jetzt-Linie in der Spalte von heute. Antippen einer Spalte öffnet diesen Tag.
 *
 * @param days gezeigte Tage
 * @param plans Plan je Tag, gleiche Reihenfolge
 * @param now aktueller Zeitpunkt
 * @param hasNote ob ein Tag eine Notiz hat
 * @param onPick wird mit dem angetippten Tag aufgerufen
 */
@Composable
internal fun MultiDayView(days: List<LocalDate>, plans: List<List<PlanBlock>>, now: LocalDateTime, hasNote: (LocalDate) -> Boolean, onPick: (LocalDate) -> Unit) {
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

/**
 * Eine Spalte: Blöcke als Kacheln in ihrer Farbe, Name so weit Platz ist; Vergangenes gedimmt, Laufendes umrandet.
 *
 * @param day Datum der Spalte
 * @param plan Blöcke dieses Tages
 * @param today heutiges Datum
 * @param nowSec Sekunden seit Mitternacht
 * @param compact true = schmale Spalten (Woche)
 * @param modifier Compose-Modifier
 */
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

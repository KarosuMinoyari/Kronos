/*
 * Mahlzeiten-Verlauf mit Wochentabelle.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.logik.HistoryRow
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealLog.historyRows
import de.oscar.tagesplan.kueche.logik.OverviewStats.weekStart
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Kurzer Wochentag */
private val WEEKDAY = DateTimeFormatter.ofPattern("EE", Locale.GERMAN)

/** Datum ohne Jahr */
private val SHORT_DATE = DateTimeFormatter.ofPattern("d.M.", Locale.GERMAN)

/** Überschrift eines Tages */
private val DAY_TITLE = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN)

/**
 * Kleines Listen-Symbol neben dem Recap-Symbol oben rechts in der Küchen-Übersicht.
 *
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
internal fun HistoryIcon(onClick: () -> Unit) {
    Box(
        Modifier.size(48.dp).clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = "Mahlzeiten-Verlauf öffnen" },
        contentAlignment = Alignment.Center,
    ) {
        Canvas(Modifier.size(20.dp)) {
            val h = size.height / 7
            listOf(1f, 0.7f, 0.85f).forEachIndexed { i, w -> drawRect(Ink.Primary, Offset(0f, i * 3 * h), Size(size.width * w, h)) }
        }
    }
}

/**
 * Alle Mahlzeiten und Snacks nach Tagen, neueste zuerst; Antippen ändert, „Nachtragen“ fügt Fehlendes hinzu.
 *
 * @param onClose wird beim Schließen aufgerufen
 * @param onChanged wird nach einer Änderung aufgerufen
 */
@Composable
internal fun MealHistoryScreen(onClose: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val store = remember { MealStore(context) }
    var version by remember { mutableIntStateOf(0) }
    // Eintrag im Editor
    var editing by remember { mutableStateOf<HistoryRow?>(null) }
    // true = „Nachtragen“ offen
    var adding by remember { mutableStateOf(false) }
    val rows = remember(version) { historyRows(store.records, store.snacks) }
    // Vorbelegung aus der angetippten Zelle der Wochentabelle
    var preset by remember { mutableStateOf<Pair<LocalDate, Meal>?>(null) }
    // Gezeigte Woche der Tabelle
    var monday by remember { mutableStateOf(weekStart(LocalDate.now())) }
    val close = { editing = null; adding = false; preset = null }
    val done = { close(); version++; onChanged() }

    FullScreen("Mahlzeiten-Verlauf", onClose) {
        if (editing != null || adding) {
            item { HistoryEditor(editing, store, done, close, preset) }
            return@FullScreen
        }
        item {
            WeekTable(monday, rows, { day, meal -> version >= 0 && store.skipped(day, meal) }, { monday = it }) { day, meal, row ->
                if (row != null) editing = row else { preset = day to meal; adding = true }
            }
            Spacer(Modifier.height(10.dp))
            TextAction("+ Nachtragen", BlockColors.Green) { adding = true }
            if (rows.isEmpty()) Text("Noch nichts eingetragen.", style = Type.RowHint, color = Ink.Tertiary)
        }
        rows.groupBy { it.day }.forEach { (day, list) ->
            item {
                Spacer(Modifier.height(14.dp))
                Label(day.format(DAY_TITLE))
            }
            items(list.size) { i ->
                HistoryLine(list[i]) { editing = list[i] }
            }
        }
    }
}

/**
 * Eine Zeile des Verlaufs (auch in der Küchen-Übersicht für heute).
 *
 * @param r Zeile des Verlaufs
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
internal fun HistoryLine(r: HistoryRow, onClick: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(onClickLabel = "Bearbeiten", onClick = onClick).padding(vertical = 6.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Text(r.time?.let(::formatClock) ?: "–:–", style = Type.Clock, color = Ink.Tertiary)
        Spacer(Modifier.width(12.dp))
        Column(Modifier.weight(1f)) {
            Text(r.kind, style = Type.RowTitle, color = Ink.Primary)
            val line = listOf(r.detail, if (r.edited) "bearbeitet" else "").filter { it.isNotEmpty() }.joinToString(" · ")
            if (line.isNotEmpty()) Text(line, style = Type.RowHint, color = if (r.edited) BlockColors.Yellow else Ink.Tertiary)
        }
        Column(horizontalAlignment = Alignment.End) {
            Text(r.kcal?.let { "$it kcal" } ?: "– kcal", style = Type.Clock, color = Ink.Secondary, maxLines = 1)
            Text(r.cents?.let(::formatEuro) ?: "–", style = Type.Clock, color = Ink.Secondary, maxLines = 1)
        }
    }
}

/**
 * Woche als Tabelle: je Tag Frühstück, Mittag, Abend. Antippen ändert oder trägt nach.
 *
 * @param monday Montag der Woche
 * @param rows Zeilen des Verlaufs
 * @param skipped sagt, ob eine Mahlzeit ausgelassen wurde
 * @param onWeek wird beim Blättern aufgerufen
 * @param onCell wird beim Antippen einer Zelle aufgerufen
 */
@Composable
private fun WeekTable(
    monday: LocalDate,
    rows: List<HistoryRow>,
    skipped: (LocalDate, Meal) -> Boolean,
    onWeek: (LocalDate) -> Unit,
    onCell: (LocalDate, Meal, HistoryRow?) -> Unit,
) {
    val today = LocalDate.now()
    Row(verticalAlignment = Alignment.CenterVertically) {
        TextAction("‹ Woche", Ink.Secondary) { onWeek(monday.minusWeeks(1)) }
        Spacer(Modifier.weight(1f))
        Label("${SHORT_DATE.format(monday)} – ${SHORT_DATE.format(monday.plusDays(6))}")
        Spacer(Modifier.weight(1f))
        TextAction("Woche ›", if (monday < weekStart(today)) Ink.Secondary else Ink.Hairline) { if (monday < weekStart(today)) onWeek(monday.plusWeeks(1)) }
    }
    Row(Modifier.fillMaxWidth().padding(vertical = 6.dp)) {
        Spacer(Modifier.width(44.dp))
        Meal.entries.forEach { Box(Modifier.weight(1f).padding(horizontal = 4.dp)) { Label(it.short) } }
    }
    (0L..6L).map(monday::plusDays).forEach { day ->
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Text(WEEKDAY.format(day), style = Type.RowHint, color = if (day == today) Ink.Primary else Ink.Tertiary, modifier = Modifier.width(44.dp))
            Meal.entries.forEach { meal ->
                val found = rows.filter { it.day == day && it.record?.meal == meal }
                val text = found.joinToString(", ") { r -> r.record!!.let { it.dish ?: if (it.away) "auswärts" else "gekocht" } }
                    .ifEmpty { if (skipped(day, meal)) "nicht gegessen" else "–" }
                Box(
                    Modifier.weight(1f).heightIn(min = 52.dp)
                        .clickable(enabled = !day.isAfter(today), onClickLabel = "${meal.title} bearbeiten") { onCell(day, meal, found.firstOrNull()) }
                        .padding(4.dp),
                    contentAlignment = Alignment.CenterStart,
                ) { Text(text, style = Type.RowHint, color = if (found.isEmpty()) Ink.Tertiary else Ink.Primary, maxLines = 3) }
            }
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

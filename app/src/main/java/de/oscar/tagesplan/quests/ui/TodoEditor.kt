/*
 * Editor für einen Eintrag der To-do-Liste (TodoSection.kt): Mahlzeit mit Punkten oder eigene Aufgabe mit Stufe und
 * Zeitplan (global/logik/Tasks.kt).
 */
package de.oscar.tagesplan.quests.ui

import de.oscar.tagesplan.global.logik.TaskRules.windowLabel
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Arrangement
import java.time.LocalDate
import java.time.DayOfWeek
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.logik.XpRules.seasonOf
import de.oscar.tagesplan.global.logik.TaskRules.parseTaskDate
import de.oscar.tagesplan.global.logik.TaskRules.formatTaskDate
import de.oscar.tagesplan.global.logik.WEEKDAY_SHORT
import de.oscar.tagesplan.global.logik.TaskPlan
import de.oscar.tagesplan.global.logik.TaskLevel
import de.oscar.tagesplan.global.logik.MAX_SPAN_TARGET
import de.oscar.tagesplan.global.logik.MAX_SPAN_DAYS
import de.oscar.tagesplan.global.logik.LONG_WEEKLY_BUDGET
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.MAX_TODO_POINTS
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type

/** Wann eine eigene Aufgabe dran ist, als Auswahl im Editor. */
private enum class PlanKind(val label: String) { Daily("Täglich"), Weekdays("Wochentage"), Once("Einmal"), Span("Länger") }

/**
 * Auswahl zu einem Zeitplan.
 *
 * @param plan Zeitplan
 * @return Eintrag der Auswahl
 */
private fun kindOf(plan: TaskPlan) = when (plan) {
    TaskPlan.Daily -> PlanKind.Daily
    is TaskPlan.Weekdays -> PlanKind.Weekdays
    is TaskPlan.Once -> PlanKind.Once
    is TaskPlan.Span -> PlanKind.Span
}

/**
 * Editor für einen Eintrag. Mahlzeit: Name, Uhrzeit (optional), Punkte 0–10. Eigene Aufgabe: Name, Uhrzeit, Stufe und
 * wann (täglich, an Wochentagen, einmal, länger: Kalenderwoche oder n Tage, Anzahl, Wiederholen). Löschen nicht bei
 * Frühstück (braucht der Wecker).
 *
 * @param initial Ausgangswert beim Öffnen
 * @param canDelete true = Löschen anbieten
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 * @param onDelete wird beim Löschen aufgerufen
 * @param onCancel wird beim Abbrechen aufgerufen
 * @param today heutiges Datum (Vorgaben und Prüfung)
 */
@Composable
internal fun TodoEditor(initial: TodoItem, canDelete: Boolean, onSave: (TodoItem) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit, today: LocalDate = LocalDate.now()) {
    val meal = initial.isMeal
    val span = initial.plan as? TaskPlan.Span
    // Eingabe Name
    var name by remember { mutableStateOf(initial.name) }
    // Eingabe Uhrzeit
    var time by remember { mutableStateOf(initial.time?.let(::formatClock).orEmpty()) }
    // Eingabe Punkte
    var points by remember { mutableStateOf(initial.points.toString()) }
    // Gewählte Stufe
    var level by remember { mutableStateOf(initial.level) }
    // Art des Zeitplans
    var kind by remember { mutableStateOf(kindOf(initial.plan)) }
    // Gewählte Wochentage
    var days by remember { mutableStateOf((initial.plan as? TaskPlan.Weekdays)?.days ?: setOf(today.dayOfWeek)) }
    // Eingabe Datum bei „einmal“
    var date by remember { mutableStateOf(formatTaskDate((initial.plan as? TaskPlan.Once)?.date ?: today)) }
    // true = längere Aufgabe läuft wochenweise
    var week by remember { mutableStateOf(span?.week ?: true) }
    // Eingabe Zeitraum in Tagen
    var spanDays by remember { mutableStateOf((span?.days ?: 7).toString()) }
    // Eingabe Zielzahl
    var target by remember { mutableStateOf((span?.target ?: 1).toString()) }
    // true = beginnt nach dem Zeitraum neu
    var repeat by remember { mutableStateOf(span?.repeat ?: false) }
    // Meldung bei ungültiger Eingabe
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier
            .padding(vertical = 12.dp)
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp))
            .padding(18.dp),
    ) {
        Field("Name", name, { name = it })
        Field("Uhrzeit (optional)", time, { time = it }, KeyboardType.Number, mono = true)
        if (meal) {
            Field("Punkte (0–$MAX_TODO_POINTS)", points, { points = it.filter(Char::isDigit).take(2) }, KeyboardType.Number, mono = true)
        } else {
            val long = kind == PlanKind.Span
            SortChips(TaskLevel.entries, level, { "${it.label} ${if (long) it.longXp else it.xp}" }, title = "Stufe") { level = it }
            Spacer(Modifier.height(6.dp))
            Label("Wann")
            SortChips(PlanKind.entries, kind, { it.label }, title = "") { kind = it }
            Spacer(Modifier.height(10.dp))
            // Zeitraum und Ausnahmen kommen nur aus einer Datei und bleiben beim Speichern.
            windowLabel(initial.copy(plan = TaskPlan.Daily)).takeIf { kind == PlanKind.Daily || kind == PlanKind.Weekdays }?.let {
                Text("Aus der Datei: $it", style = Type.RowHint, color = Ink.Tertiary)
                Spacer(Modifier.height(6.dp))
            }
            when (kind) {
                PlanKind.Daily -> {}
                PlanKind.Weekdays -> DayChips(days) { days = it }
                PlanKind.Once -> Field("Datum (TT.MM.JJJJ)", date, { date = it }, KeyboardType.Number, mono = true)
                PlanKind.Span -> {
                    SortChips(listOf(true, false), week, { if (it) "Kalenderwoche" else "Tage" }, title = "Zeitraum") { week = it }
                    Spacer(Modifier.height(10.dp))
                    if (!week) Field("Tage (1–$MAX_SPAN_DAYS)", spanDays, { spanDays = it.filter(Char::isDigit).take(2) }, KeyboardType.Number, mono = true)
                    Field("Wie oft (1–$MAX_SPAN_TARGET)", target, { target = it.filter(Char::isDigit).take(2) }, KeyboardType.Number, mono = true)
                    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).toggleable(repeat, role = Role.Switch) { repeat = it }, verticalAlignment = Alignment.CenterVertically) {
                        Text("Wiederholen", style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                        Label(if (repeat) "AN" else "AUS", color = if (repeat) BlockColors.Green else Ink.Tertiary)
                    }
                    Text(
                        "XP beim letzten Schritt, Wochenbudget $LONG_WEEKLY_BUDGET XP. Endet spätestens mit der Saison (${formatTaskDate(seasonOf(today).end)}).",
                        style = Type.RowHint, color = Ink.Tertiary,
                    )
                }
            }
        }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = Type.RowHint, color = BlockColors.Red)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val parsedTime = if (time.isBlank()) null else parseClock(time)
                val p = points.toIntOrNull() ?: 0
                val onceDate = parseTaskDate(date, today)
                val n = spanDays.toIntOrNull() ?: 0
                val t = target.toIntOrNull() ?: 0
                error = when {
                    name.isBlank() -> "Bitte einen Namen eingeben."
                    time.isNotBlank() && parsedTime == null -> "Uhrzeit als HH:MM eingeben oder leer lassen."
                    meal && p > MAX_TODO_POINTS -> "Höchstens $MAX_TODO_POINTS Punkte."
                    meal -> null
                    kind == PlanKind.Weekdays && days.isEmpty() -> "Mindestens einen Wochentag wählen."
                    kind == PlanKind.Once && (onceDate == null || onceDate.isBefore(today)) -> "Datum als TT.MM.JJJJ, heute oder später."
                    kind == PlanKind.Span && !week && n !in 1..MAX_SPAN_DAYS -> "Tage von 1 bis $MAX_SPAN_DAYS."
                    kind == PlanKind.Span && t !in 1..MAX_SPAN_TARGET -> "Wie oft: 1 bis $MAX_SPAN_TARGET."
                    else -> null
                }
                if (error == null) {
                    val plan = when {
                        meal -> initial.plan
                        kind == PlanKind.Daily -> TaskPlan.Daily
                        kind == PlanKind.Weekdays -> TaskPlan.Weekdays(days)
                        kind == PlanKind.Once -> TaskPlan.Once(onceDate!!)
                        // Ein bestehender Zeitraum behält seinen Beginn (der Fortschritt hängt daran).
                        else -> TaskPlan.Span(span?.start ?: today, week, if (week) 7 else n, t, repeat)
                    }
                    onSave(initial.copy(name = name.trim(), time = parsedTime, points = if (meal) p else initial.points, level = level, plan = plan))
                }
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary, onCancel)
            if (canDelete) {
                Spacer(Modifier.weight(1f))
                TextAction("Löschen", BlockColors.Red, onDelete)
            }
        }
    }
}

/**
 * Wochentage Mo–So zum An- und Abwählen.
 *
 * @param days gewählte Tage
 * @param onChange wird mit der neuen Auswahl aufgerufen
 */
@Composable
private fun DayChips(days: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { d ->
            val on = d in days
            Column(
                Modifier.heightIn(min = 44.dp).toggleable(on, role = Role.Checkbox) { onChange(if (it) days + d else days - d) }.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label(WEEKDAY_SHORT[d.ordinal], color = if (on) Ink.Primary else Ink.Tertiary)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(18.dp).height(2.dp).background(if (on) Ink.Primary else Color.Transparent))
            }
        }
    }
}

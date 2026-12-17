/*
 * Editor für einen Block.
 */
package de.oscar.tagesplan.tagesplan.ui

import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.logik.WakeRules.isAutoScored
import de.oscar.tagesplan.global.logik.TaskRules.levelForPoints
import de.oscar.tagesplan.global.logik.TaskLevel
import de.oscar.tagesplan.global.logik.OWN_DAILY_BUDGET
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type

/**
 * Aufgeklappter Editor für einen Block. [onSave] gibt einen Fehlertext zurück oder null.
 *
 * @param initial Ausgangswert beim Öffnen
 * @param canDelete true = Löschen anbieten
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 * @param onDelete wird beim Löschen aufgerufen
 * @param onCancel wird beim Abbrechen aufgerufen
 */
@Composable
internal fun BlockEditor(
    initial: PlanBlock,
    canDelete: Boolean,
    onSave: (PlanBlock) -> String?,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    // Eingabe Name
    var title by remember { mutableStateOf(initial.title) }
    // Eingabe Hinweis
    var hint by remember { mutableStateOf(initial.hint.orEmpty()) }
    // Eingabe Startzeit
    var time by remember { mutableStateOf(formatClock(initial.start)) }
    // Gewählte Farbe
    var color by remember { mutableStateOf(initial.color) }
    // Eingabe Punkte
    var points by remember { mutableStateOf(initial.points.toString()) }
    // Meldung bei ungültiger Eingabe
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(title, hint, time, color) { error = null }

    Column(
        Modifier
            .padding(vertical = 12.dp)
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(16.dp))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(18.dp),
    ) {
        Field("Start", time, { time = it }, KeyboardType.Number, mono = true)
        Field("Name", title, { title = it })
        Field("Hinweis (optional)", hint, { hint = it })
        // Aufstehen und Schlafen wertet der Wecker mit ihren Punkten; alle anderen Blöcke bringen XP nach Stufe.
        if (isAutoScored(PlanBlock(title.trim(), initial.start))) {
            Field("Punkte (Wecker bzw. Schlaf-Wertung)", points, { points = it.filter(Char::isDigit).take(3) }, KeyboardType.Number, mono = true)
        } else {
            val level = levelForPoints(points.toIntOrNull() ?: 0)
            SortChips(listOf<TaskLevel?>(null) + TaskLevel.entries, level, { it?.let { l -> "${l.label} ${l.xp}" } ?: "Keine" }, title = "„Erledigt“") {
                points = (it?.xp ?: 0).toString()
            }
            Text("XP fürs Abhaken unter Heute; Tagesbudget $OWN_DAILY_BUDGET XP.", style = Type.RowHint, color = Ink.Tertiary)
            Spacer(Modifier.height(18.dp))
        }
        Label("Farbe")
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BlockColors.All.forEachIndexed { i, c ->
                val selected = c == color
                Box(
                    Modifier
                        .size(26.dp)
                        .semantics { contentDescription = "Farbe ${i + 1}" }
                        .selectable(selected, role = Role.RadioButton) { color = c }
                        .then(if (selected) Modifier.border(2.dp, Ink.Primary, RoundedCornerShape(6.dp)) else Modifier)
                        .padding(4.dp)
                        .background(c, RoundedCornerShape(3.dp)),
                )
            }
        }
        error?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, style = Type.RowHint, color = BlockColors.Red)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val start = parseClock(time)
                error = if (start == null) {
                    "Startzeit als HH:MM eingeben, z. B. 06:15."
                } else {
                    onSave(PlanBlock(title.trim(), start, hint.trim().ifBlank { null }, color, points.toIntOrNull() ?: 0))
                }
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary, onCancel)
            Spacer(Modifier.weight(1f))
            if (canDelete) TextAction("Löschen", BlockColors.Red, onDelete)
        }
    }
}

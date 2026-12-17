/*
 * Editor für einen To-do-Eintrag.
 */
package de.oscar.tagesplan.quests.ui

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

/**
 * Editor für einen Eintrag: Name, Uhrzeit (optional), Punkte 0–10, Löschen (nicht bei Frühstück, das braucht der Wecker).
 *
 * @param initial Ausgangswert beim Öffnen
 * @param canDelete true = Löschen anbieten
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 * @param onDelete wird beim Löschen aufgerufen
 * @param onCancel wird beim Abbrechen aufgerufen
 */
@Composable
internal fun TodoEditor(initial: TodoItem, canDelete: Boolean, onSave: (TodoItem) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var time by remember { mutableStateOf(initial.time?.let(::formatClock).orEmpty()) }
    var points by remember { mutableStateOf(initial.points.toString()) }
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
        Field("Punkte (0–$MAX_TODO_POINTS)", points, { points = it.filter(Char::isDigit).take(2) }, KeyboardType.Number, mono = true)
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = Type.RowHint, color = BlockColors.Red)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val parsedTime = if (time.isBlank()) null else parseClock(time)
                val p = points.toIntOrNull() ?: 0
                error = when {
                    name.isBlank() -> "Bitte einen Namen eingeben."
                    time.isNotBlank() && parsedTime == null -> "Uhrzeit als HH:MM eingeben oder leer lassen."
                    p > MAX_TODO_POINTS -> "Höchstens $MAX_TODO_POINTS Punkte."
                    else -> null
                }
                if (error == null) onSave(initial.copy(name = name.trim(), time = parsedTime, points = p))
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

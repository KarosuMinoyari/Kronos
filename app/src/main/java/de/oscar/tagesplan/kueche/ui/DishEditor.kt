/*
 * Rezept-Editor.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Arrangement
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
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.logik.Dish
import de.oscar.tagesplan.kueche.logik.Ingredients.formatAmount
import de.oscar.tagesplan.kueche.logik.Ingredients.ingredientFrom

/**
 * Rezept bearbeiten: Name, Kochzeit, Zutaten mit Richtwert-Mengen (je ein Feld für Zutat und Menge).
 *
 * @param initial Ausgangswert beim Öffnen
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 * @param onDelete wird beim Löschen aufgerufen
 * @param onCancel wird beim Abbrechen aufgerufen
 */
@Composable
internal fun DishEditor(initial: Dish, onSave: (Dish) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
    // Eingabe Rezeptname
    var name by remember { mutableStateOf(initial.name) }
    // Eingabe Kochzeit
    var minutes by remember { mutableStateOf(initial.cookMinutes.toString()) }
    // Je Zutat ein Paar (Name, Menge mit Einheit); leere Zeilen zählen nicht.
    var rows by remember {
        mutableStateOf(initial.ingredients.map { i -> i.name to listOfNotNull(i.amount?.let(::formatAmount), i.unit.ifEmpty { null }).joinToString(" ") }.ifEmpty { listOf("" to "") })
    }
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
        Field("Kochzeit (Minuten)", minutes, { minutes = it.filter(Char::isDigit).take(3) }, KeyboardType.Number, mono = true)
        Label("Zutaten · Menge z. B. „250 g“, „2“, „1 EL“")
        Spacer(Modifier.height(12.dp))
        rows.forEachIndexed { i, (ing, amount) ->
            /**
             * Ersetzt eine Zutatenzeile.
             *
             * @param row Zeile
             */
            fun set(row: Pair<String, String>) { rows = rows.toMutableList().also { it[i] = row } }
            Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
                Column(Modifier.weight(1f)) { Field("Zutat", ing, { set(it to amount) }) }
                Column(Modifier.width(96.dp)) { Field("Menge", amount, { set(ing to it) }, mono = true) }
            }
        }
        TextAction("+ Zutat", BlockColors.Green) { rows = rows + ("" to "") }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = Type.RowHint, color = BlockColors.Red)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val filled = rows.filter { it.first.isNotBlank() }
                val list = filled.mapNotNull { ingredientFrom(it.first, it.second) }
                val wrong = filled.firstOrNull { ingredientFrom(it.first, it.second) == null }
                val m = minutes.toIntOrNull()
                error = when {
                    name.isBlank() -> "Bitte einen Namen eingeben."
                    m == null || m == 0 -> "Kochzeit in Minuten eingeben."
                    wrong != null -> "Menge bei „${wrong.first}“ nicht lesbar (g, kg, ml, l, EL, TL, Stk, Prise, Dose, Pck, Bund, Glas)."
                    list.isEmpty() -> "Mindestens eine Zutat eingeben."
                    else -> null
                }
                if (error == null) onSave(initial.copy(name = name.trim(), cookMinutes = m!!, ingredients = list))
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary, onCancel)
            Spacer(Modifier.weight(1f))
            TextAction("Löschen", BlockColors.Red, onDelete)
        }
    }
}

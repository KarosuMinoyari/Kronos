/*
 * Eingabe eines Snacks.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.logik.MealCosts.formatCents
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.SnackBudget.recentSnacks

/**
 * Snack: Kalorien und Preis (Preis optional, Standard 0), Schnellauswahl der letzten, Foto der Nährwerttabelle.
 *
 * @param ui Zustand der Eingabe
 * @param scanner Foto- und Texterkennung
 * @param store zugehöriger Speicher
 */
@Composable
internal fun SnackBody(ui: MealUi, scanner: Scanner, store: MealStore) {
    val input = ui.input
    val old = remember(input.snackId) { input.snackId?.let { id -> store.snacks.firstOrNull { it.id == id } } }
    val recent = remember { recentSnacks(store.snacks) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Snack", style = Type.NextTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
        TextAction("Abbrechen", Ink.Secondary, ui::close)
    }
    Label(if (old != null) "Ändern" else "Kalorien und Preis", color = BlockColors.Yellow)
    Spacer(Modifier.height(14.dp))
    if (old == null && recent.isNotEmpty()) {
        Label("Zuletzt")
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.take(3).forEach { s ->
                Choice("${s.kcal} kcal · ${formatEuro(s.cents)}", false, Modifier.weight(1f)) {
                    ui.update { it.copy(typed = it.typed + mapOf("Kcal" to s.kcal.toString(), "Price" to formatCents(s.cents)), read = emptySet()) }
                }
            }
        }
        if (recent.size > 3) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.drop(3).forEach { s ->
                Choice("${s.kcal} kcal · ${formatEuro(s.cents)}", false, Modifier.weight(1f)) {
                    ui.update { it.copy(typed = it.typed + mapOf("Kcal" to s.kcal.toString(), "Price" to formatCents(s.cents)), read = emptySet()) }
                }
            }
            if (recent.size == 4) Box(Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldBox(ui, AwayField.Kcal, Modifier.weight(1f))
        FieldBox(ui, AwayField.Price, Modifier.weight(1f))
    }
    ScanActions(scanner, "Nährwerttabelle")
    Text("Das Foto liest die Kalorien als Vorschlag, meist je 100 g: bitte prüfen. Preis leer = 0.", style = Type.RowHint, color = Ink.Tertiary)
    Spacer(Modifier.height(10.dp))
    NumPad { typeKey(ui, it) }
    Spacer(Modifier.height(20.dp))
    val kcal = input.typed["Kcal"]?.toIntOrNull() ?: 0
    val cents = parseCents(input.typed["Price"].orEmpty()) ?: 0
    Box(
        Modifier.fillMaxWidth().height(56.dp).background(if (kcal > 0 || cents > 0) BlockColors.Yellow else Ink.Tertiary, RoundedCornerShape(4.dp)).clickable {
            if (kcal > 0 || cents > 0) {
                if (old != null) store.replaceSnack(old, old.copy(kcal = kcal, cents = cents)) else store.addSnack(kcal, cents)
                ui.close()
                ui.changed()
            }
        },
        contentAlignment = Alignment.Center,
    ) { Label(if (old != null) "Speichern" else "Eintragen", color = Ink.Background) }
    if (old != null) TextAction("Löschen", BlockColors.Red) { store.replaceSnack(old, null); ui.close(); ui.changed() }
}

/*
 * Zahlenblock und Felder der Essens-Eingabe.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.logik.Currency
import de.oscar.tagesplan.kueche.logik.Facts
import de.oscar.tagesplan.kueche.logik.Ingredients.formatAmount
import de.oscar.tagesplan.kueche.logik.InputKind
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.MealInput
import de.oscar.tagesplan.kueche.logik.Nutrient
import de.oscar.tagesplan.kueche.logik.ScanResult

/**
 * Felder der Eingabe; [type] fügt eine Taste an (Preis in Cent-Schreibweise, Kalorien ganzzahlig).
 *
 * @property label Beschriftung
 * @property unit Einheit
 */
internal enum class AwayField(val label: String, val unit: String) {
    Price("Preis", ""), Grams("Gewicht", "g"), Kcal("Kalorien", "kcal"), Protein("Eiweiß", "g"), Fat("Fett", "g"), Carbs("Kohlenhydrate", "g"), Fiber("Ballaststoffe", "g");

    /** Auswärts stehen nur Preis und Gewicht zur Eingabe; die Nährwerte kommen vom Foto (Kalorien beim Snack von Hand). */
    val unitLabel get() = if (this == Price) Currency.symbol else unit

    /**
     * Fügt eine Taste in das Feld ein.
     *
     * @param current bisheriger Feldtext
     * @param key gedrückte Taste
     * @return neuer Feldtext
     */
    fun type(current: String, key: Char): String = when {
        key == '⌫' -> current.dropLast(1)
        key == ',' -> if (this == Kcal || this == Grams || current.isEmpty() || ',' in current) current else "$current,"
        this == Price -> (current + key).takeIf { parseCents(it) != null } ?: current
        this == Kcal -> if (current.length < 4) current + key else current
        this == Grams -> if (current.length < 4) current + key else current
        else -> if (current.length < 6) current + key else current
    }
}

/**
 * Gelesenes als Vorschlag in die Eingabe (Meal: alle Felder, Snack: nur Kalorien); bestätigt wird mit dem Knopf.
 *
 * @param input aktuelle Eingabe
 * @param r vom Foto gelesene Werte
 * @return neue Eingabe
 */
internal fun applyScan(input: MealInput, r: ScanResult): MealInput {
    val got = if (input.kind == InputKind.Snack) mapOf(AwayField.Kcal to r.kcal?.let { Math.round(it).toDouble() })
    else mapOf(
        AwayField.Kcal to r.kcal?.let { Math.round(it).toDouble() }, AwayField.Protein to r.nutrients[Nutrient.Protein], AwayField.Fat to r.fat,
        AwayField.Carbs to r.carbs, AwayField.Fiber to r.nutrients[Nutrient.Fiber],
    )
    val found = got.filterValues { it != null }
    return input.copy(
        typed = input.typed + found.entries.associate { it.key.name to formatAmount(it.value!!) },
        read = found.keys.map { it.name }.toSet(),
        extras = if (input.kind == InputKind.Snack) input.extras else r.nutrients - Nutrient.Protein - Nutrient.Fiber,
    )
}

/**
 * Baut die Nährwerte eines Auswärts-Essens aus den Feldern.
 *
 * @param typed getippte Werte je Feld
 * @param extras weitere Nährstoffe
 * @return Werte oder null, wenn alles leer ist
 */
internal fun awayFacts(typed: Map<String, String>, extras: Map<Nutrient, Double>): Facts? {
    /**
     * Liest ein Feld als Zahl.
     *
     * @param f Feld der Eingabe
     * @return Zahl oder null
     */
    fun n(f: AwayField) = typed[f.name]?.replace(',', '.')?.toDoubleOrNull()
    val protein = n(AwayField.Protein)?.let { Nutrient.Protein to it }
    val fiber = n(AwayField.Fiber)?.let { Nutrient.Fiber to it }
    return Facts(n(AwayField.Kcal), n(AwayField.Fat), n(AwayField.Carbs), extras + listOfNotNull(protein, fiber)).takeIf { !it.isEmpty }
}

/**
 * Eigener Zahlenblock ohne System-Tastatur.
 *
 * @param onKey wird mit der gedrückten Taste aufgerufen
 */
@Composable
internal fun NumPad(onKey: (Char) -> Unit) {
    listOf("123", "456", "789", ",0⌫").forEach { line ->
        Row(Modifier.fillMaxWidth()) {
            line.forEach { key ->
                Box(Modifier.weight(1f).height(54.dp).clickable { onKey(key) }, contentAlignment = Alignment.Center) {
                    Text(key.toString(), style = Type.Countdown.copy(fontSize = Type.NextTitle.fontSize), color = Ink.Primary)
                }
            }
        }
    }
}

/**
 * Schreibt eine Taste in das gewählte Feld.
 *
 * @param ui Zustand der Eingabe
 * @param key gedrückte Taste
 */
internal fun typeKey(ui: MealUi, key: Char) = ui.update {
    val field = AwayField.valueOf(it.target)
    it.copy(typed = it.typed + (it.target to field.type(it.typed[it.target].orEmpty(), key)), read = it.read - it.target)
}

/**
 * Antippbares Zahlenfeld.
 *
 * @param ui Zustand der Eingabe
 * @param f Feld der Eingabe
 * @param modifier Compose-Modifier
 */
@Composable
internal fun FieldBox(ui: MealUi, f: AwayField, modifier: Modifier) {
    val input = ui.input
    val value = input.typed[f.name].orEmpty()
    Column(
        modifier.border(1.dp, if (f.name == input.target) BlockColors.Yellow else Ink.Hairline, RoundedCornerShape(4.dp))
            .clickable { ui.update { it.copy(target = f.name) } }.padding(10.dp),
    ) {
        Label(f.label, color = if (f.name == input.target) BlockColors.Yellow else Ink.Tertiary)
        Text(if (value.isEmpty()) "–" else value + " " + f.unitLabel, style = Type.Clock, color = if (value.isEmpty()) Ink.Tertiary else Ink.Primary, maxLines = 1)
        if (f.name in input.read) Text("gelesen", style = Type.RowHint, color = BlockColors.Green)
    }
}

/**
 * Kamera und Galerie als Felder neben dem Preis.
 *
 * @param label Beschriftung
 * @param enabled true = eingeschaltet bzw. bedienbar
 * @param modifier Compose-Modifier
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
internal fun PhotoBox(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp)).clickable(enabled = enabled, onClick = onClick).padding(10.dp),
        contentAlignment = Alignment.Center,
    ) { Label(label, color = BlockColors.Green) }
}

/**
 * Auswahlfeld mit Rahmen.
 *
 * @param text Text
 * @param selected aktuell gewählter Eintrag
 * @param modifier Compose-Modifier
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
internal fun Choice(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).border(1.dp, if (selected) BlockColors.Yellow else Ink.Hairline, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick).semantics { contentDescription = text + if (selected) " gewählt" else "" }.padding(12.dp),
        contentAlignment = Alignment.Center,
    ) { Label(text, color = if (selected) BlockColors.Yellow else Ink.Secondary) }
}

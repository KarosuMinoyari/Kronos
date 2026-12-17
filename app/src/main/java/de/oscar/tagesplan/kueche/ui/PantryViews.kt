/*
 * Vorrat: Zeilen, Schnelleingabe und Editor.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.logik.Currency
import de.oscar.tagesplan.kueche.logik.Facts
import de.oscar.tagesplan.kueche.logik.Food
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.Ingredients.formatAmount
import de.oscar.tagesplan.kueche.logik.Ingredients.formatIngredient
import de.oscar.tagesplan.kueche.logik.Ingredients.ingredientFrom
import de.oscar.tagesplan.kueche.logik.MealCosts.formatCents
import de.oscar.tagesplan.kueche.logik.MealCosts.mealCost
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.MealCosts.stapleShare
import de.oscar.tagesplan.kueche.logik.Nutrient
import de.oscar.tagesplan.kueche.logik.NutritionLabel.estimatedNames
import de.oscar.tagesplan.kueche.logik.OverviewStats.priceAmount
import de.oscar.tagesplan.kueche.logik.OverviewStats.priceLabel
import de.oscar.tagesplan.kueche.logik.Pantry.isLow
import de.oscar.tagesplan.kueche.logik.Stock

/**
 * Neue Zutat: nur Name, darunter nebeneinander Preis (für die ganze Menge) und Menge (z. B. „500 g“ oder „3“).
 *
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 * @param onClose wird beim Schließen aufgerufen
 */
@Composable
internal fun QuickAdd(onSave: (Ingredient, Int?) -> Unit, onClose: () -> Unit) {
    // Eingabe Name
    var name by remember { mutableStateOf("") }
    // Eingabe Preis
    var price by remember { mutableStateOf("") }
    // Eingabe Menge
    var amount by remember { mutableStateOf("") }
    // Meldung bei ungültiger Eingabe
    var error by remember { mutableStateOf<String?>(null) }
    Column(Modifier.padding(vertical = 12.dp)) {
        Field("Name", name, { name = it.take(40) })
        Row(horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            Column(Modifier.weight(1f)) { Field("Preis (${Currency.symbol})", price, { price = decimal(it) }, KeyboardType.Decimal, mono = true) }
            Column(Modifier.weight(1f)) { Field("Menge, z. B. 500 g", amount, { amount = it.take(14) }, mono = true) }
        }
        error?.let { Text(it, style = Type.RowHint, color = BlockColors.Red) }
        Spacer(Modifier.height(10.dp))
        Row {
            TextAction("Hinzufügen", BlockColors.Green) {
                val item = ingredientFrom(name.trim(), amount.trim())
                val cents = price.takeIf { it.isNotBlank() }?.let(::parseCents)
                error = when {
                    name.isBlank() -> "Bitte einen Namen eingeben."
                    item == null -> "Menge nicht lesbar (z. B. 500 g, 3, 1 l)."
                    price.isNotBlank() && cents == null -> "Preis z. B. als 1,29 eingeben."
                    else -> null
                }
                if (error == null) onSave(item!!, cents)
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary, onClose)
        }
    }
}

/**
 * Zeile im Vorrat: Menge, Status, Plus und Minus; Antippen öffnet den Editor.
 *
 * @param item Zutat
 * @param start Beginn
 * @param onStep wird mit +1 oder -1 aufgerufen
 * @param onOpen wird beim Öffnen aufgerufen
 */
@Composable
internal fun PantryRow(item: Ingredient, start: Ingredient?, onStep: (Int) -> Unit, onOpen: () -> Unit) {
    val low = isLow(item)
    Column(Modifier.clickable(role = Role.Button, onClick = onOpen)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
            if (low) {
                Box(Modifier.size(8.dp).background(BlockColors.Red))
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(formatIngredient(item), style = Type.RowTitle, color = Ink.Primary)
                val state = listOfNotNull(
                    item.stock?.let { "Stand: ${it.label}" },
                    start?.amount?.takeIf { it != item.amount }?.let { "heute früh ${formatAmount(it)} ${start.unit}".trimEnd() },
                    if (item.staple) "Standard" + (item.minimum?.let { " ab ${formatAmount(it)} ${item.unit}".trimEnd() } ?: "") else null,
                    if (low) "knapp" else null,
                ).joinToString(" · ")
                if (state.isNotEmpty()) Text(state, style = Type.RowHint, color = if (low) BlockColors.Red else Ink.Tertiary)
            }
            listOf(-1 to "−", 1 to "+").forEach { (steps, sign) ->
                Box(
                    Modifier.size(48.dp).clickable(role = Role.Button, onClickLabel = "${item.name} $sign") { onStep(steps) },
                    contentAlignment = Alignment.Center,
                ) { Text(sign, style = Type.NextTitle, color = Ink.Secondary) }
            }
        }
        stapleShare(item)?.let { StockBar(it, low) }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/**
 * Zutat anlegen oder bearbeiten: Name, Menge, Einheit, Kategorie, Mindestmenge, Preis pro Einheit.
 *
 * @param item Zutat
 * @param others übrige Zutaten des Vorrats
 * @param prices Preise je Grundeinheit
 * @param facts eigene Nährwerte, null = keine
 * @param table Nährwerttabelle
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 * @param onStock wird mit dem neuen Stand aufgerufen
 * @param onRemove wird beim Entfernen aufgerufen
 * @param onClose wird beim Schließen aufgerufen
 */
@Composable
internal fun PantryEditor(
    item: Ingredient,
    others: List<String>,
    prices: Map<String, Double>,
    facts: Facts?,
    table: List<Food>,
    onSave: (Ingredient, Int?, Facts?) -> Unit,
    onStock: (Stock?) -> Unit,
    onRemove: () -> Unit,
    onClose: () -> Unit,
) {
    val before = remember(item) {
        mealCost(listOf(Ingredient(item.name, priceAmount(item.unit), item.unit)), prices).cents?.let { formatCents(it) }.orEmpty()
    }
    // Eingabe Name
    var name by remember(item) { mutableStateOf(item.name) }
    // Eingabe Menge
    var amount by remember(item) { mutableStateOf(item.amount?.let(::formatAmount).orEmpty()) }
    // Eingabe Einheit
    var unit by remember(item) { mutableStateOf(item.unit) }
    // Eingabe Kategorie
    var category by remember(item) { mutableStateOf(item.category) }
    // Schalter Standardsache
    var staple by remember(item) { mutableStateOf(item.staple) }
    // Eingabe Mindestmenge
    var minimum by remember(item) { mutableStateOf(item.minimum?.let(::formatAmount).orEmpty()) }
    // Eingabe Preis
    var price by remember(item) { mutableStateOf(before) }
    // Meldung bei ungültiger Eingabe
    var error by remember(item) { mutableStateOf<String?>(null) }
    // true = Nährwerte gelten je Portion, werden auf 100 g umgerechnet
    var perPortion by remember(item) { mutableStateOf(false) }
    // Gewicht einer Portion
    var portionGrams by remember(item) { mutableStateOf("") }
    // Eingabe Kalorien
    var kcalText by remember(item) { mutableStateOf(facts?.kcal?.let(::formatAmount).orEmpty()) }
    // Eingabe Eiweiß
    var proteinText by remember(item) { mutableStateOf(facts?.nutrients?.get(Nutrient.Protein)?.let(::formatAmount).orEmpty()) }
    // Eingabe Fett
    var fatText by remember(item) { mutableStateOf(facts?.fat?.let(::formatAmount).orEmpty()) }
    // Eingabe Kohlenhydrate
    var carbsText by remember(item) { mutableStateOf(facts?.carbs?.let(::formatAmount).orEmpty()) }
    // Eingabe Ballaststoffe
    var fiberText by remember(item) { mutableStateOf(facts?.nutrients?.get(Nutrient.Fiber)?.let(::formatAmount).orEmpty()) }
    // Weitere gelesene Werte (Vitamine, Mineralstoffe) und welche Werte vom Foto stammen.
    var extras by remember(item) { mutableStateOf(facts?.nutrients.orEmpty() - Nutrient.Protein - Nutrient.Fiber) }
    // Felder, die ein Foto gefüllt hat (für „Gelesen: …“)
    var read by remember(item) { mutableStateOf(setOf<String>()) }
    val scanner = rememberScanner { r ->
        // Gelesen wird als Vorschlag in die Felder gesetzt; bestätigt wird mit „Übernehmen“. Angaben auf der Packung gelten je 100 g.
        perPortion = false
        r.kcal?.let { kcalText = formatAmount(Math.round(it).toDouble()) }
        r.fat?.let { fatText = formatAmount(it) }
        r.carbs?.let { carbsText = formatAmount(it) }
        r.nutrients[Nutrient.Protein]?.let { proteinText = formatAmount(it) }
        r.nutrients[Nutrient.Fiber]?.let { fiberText = formatAmount(it) }
        extras = extras + (r.nutrients - Nutrient.Protein - Nutrient.Fiber)
        read = setOf("Kalorien" to r.kcal, "Fett" to r.fat, "Kohlenhydrate" to r.carbs).filter { it.second != null }.map { it.first }.toSet() +
            r.nutrients.keys.map { it.title }
    }
    Column(
        Modifier
            .padding(vertical = 12.dp)
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp))
            .padding(18.dp),
    ) {
        Field("Name", name, { name = it })
        if (item.name.isNotEmpty()) SortChips(listOf(null) + Stock.entries, item.stock, { it?.label ?: "Zahl" }, title = "Stand", onSelect = onStock)
        Field("Menge (leer = ohne Zahl)", amount, { amount = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(8) }, KeyboardType.Decimal, mono = true)
        Field("Einheit, z. B. g, ml, Stk", unit, { unit = it.take(8) })
        Field("Kategorie (optional)", category, { category = it.take(24) })
        SettingRow(
            label = "Standardsache",
            hint = "Unter der Mindestmenge kommt sie auf die Einkaufsliste.",
            value = if (staple) "AN" else "AUS",
            valueColor = if (staple) BlockColors.Green else Ink.Tertiary,
            modifier = Modifier.toggleable(staple, role = Role.Switch) { staple = it },
        )
        if (staple) Field("Mindestmenge (gleiche Einheit)", minimum, { minimum = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(8) }, KeyboardType.Decimal, mono = true)
        Field("${priceLabel(unit)} in ${Currency.symbol} (optional)", price, { price = it.take(8) }, KeyboardType.Decimal, mono = true)
        // Nährwerte: von Hand oder vom Foto der Verpackung; was leer bleibt, schätzt die App aus ihrer Tabelle.
        Spacer(Modifier.height(10.dp))
        Label("Nährwerte (optional)")
        SortChips(listOf(false, true), perPortion, { if (it) "Pro Portion" else "Pro 100 g" }, title = "Angaben") { perPortion = it }
        if (perPortion) Field("Portion in g", portionGrams, { portionGrams = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(6) }, KeyboardType.Decimal, mono = true)
        Field("Kalorien (kcal)", kcalText, { kcalText = decimal(it); read = read - "kcal" }, KeyboardType.Decimal, mono = true)
        Field("Eiweiß (g)", proteinText, { proteinText = decimal(it); read = read - "protein" }, KeyboardType.Decimal, mono = true)
        Field("Fett (g)", fatText, { fatText = decimal(it) }, KeyboardType.Decimal, mono = true)
        Field("Kohlenhydrate (g)", carbsText, { carbsText = decimal(it) }, KeyboardType.Decimal, mono = true)
        Field("Ballaststoffe (g)", fiberText, { fiberText = decimal(it); read = read - "fiber" }, KeyboardType.Decimal, mono = true)
        ScanActions(scanner, "Nährwerttabelle")
        val estimated = estimatedNames(name, table, currentFacts(kcalText, fatText, carbsText, proteinText, fiberText, extras, perPortion, portionGrams))
        Text(
            (if (read.isNotEmpty()) "Gelesen: " + read.joinToString(", ") + ". " else "") +
                if (estimated.isEmpty()) "Die Tabelle kennt diese Zutat nicht; ohne Angabe zählt der Wert nicht."
                else "Geschätzt aus der Tabelle: " + estimated.take(4).joinToString(", ") + if (estimated.size > 4) " und weitere" else "",
            style = Type.RowHint, color = Ink.Tertiary,
        )
        error?.let { Text(it, style = Type.RowHint, color = BlockColors.Red) }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val a = amount.replace(',', '.').takeIf { it.isNotBlank() }?.toDoubleOrNull()
                val m = minimum.replace(',', '.').takeIf { it.isNotBlank() }?.toDoubleOrNull()
                val cents = price.takeIf { it.isNotBlank() }?.let(::parseCents)
                error = when {
                    name.isBlank() -> "Bitte einen Namen eingeben."
                    name.trim().lowercase() in others -> "Diese Zutat gibt es schon."
                    amount.isNotBlank() && (a == null || a < 0) -> "Menge als Zahl eingeben."
                    staple && minimum.isNotBlank() && (m == null || m < 0) -> "Mindestmenge als Zahl eingeben."
                    price.isNotBlank() && cents == null -> "Preis z. B. als 1,29 eingeben."
                    perPortion && (portionGrams.replace(',', '.').toDoubleOrNull() ?: 0.0) <= 0 && listOf(kcalText, proteinText, fatText, carbsText, fiberText).any { it.isNotBlank() } -> "Portion in g eingeben."
                    else -> null
                }
                if (error == null) {
                    // Neue Zahl eingegeben: der von Hand gesetzte Stand gilt dann nicht mehr.
                    val stock = if (a != item.amount) null else item.stock
                    val changed = item.copy(
                        name = name.trim(), amount = a, unit = unit.trim(), stock = stock,
                        staple = staple, minimum = if (staple) m else null, category = category.trim(),
                    )
                    // Preis nur speichern, wenn er neu ist oder die Zutat umbenannt wurde.
                    val own = currentFacts(kcalText, fatText, carbsText, proteinText, fiberText, extras, perPortion, portionGrams)?.takeIf { !it.isEmpty }
                    onSave(changed, cents.takeIf { price != before || changed.name != item.name }, own)
                }
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Schließen", Ink.Secondary, onClose)
            Spacer(Modifier.weight(1f))
            if (item.name.isNotEmpty()) TextAction("Entfernen", BlockColors.Red, onRemove)
        }
    }
}

/**
 * Lässt nur Ziffern und Trennzeichen zu.
 *
 * @param s Text
 * @return bereinigter Text
 */
private fun decimal(s: String) = s.filter { it.isDigit() || it == ',' || it == '.' }.take(7)

/**
 * Aus den Feldern (je 100 g oder je Portion) die Nährwerte je 100 g; null, wenn die Portion fehlt.
 *
 * @param kcal Kalorien
 * @param fat Fett
 * @param carbs Kohlenhydrate
 * @param protein Eiweiß
 * @param fiber Ballaststoffe
 * @param extras weitere Nährstoffe
 * @param perPortion true = Angaben je Portion
 * @param portion Portionsgröße in g als Text
 * @return Werte oder null
 */
private fun currentFacts(kcal: String, fat: String, carbs: String, protein: String, fiber: String, extras: Map<Nutrient, Double>, perPortion: Boolean, portion: String): Facts? {
    /**
     * Liest eine Zahl mit Komma oder Punkt.
     *
     * @param t Feldtext
     * @return Zahl oder null
     */
    fun n(t: String) = t.replace(',', '.').toDoubleOrNull()
    val raw = Facts(n(kcal), n(fat), n(carbs), extras + listOfNotNull(n(protein)?.let { Nutrient.Protein to it }, n(fiber)?.let { Nutrient.Fiber to it }))
    if (!perPortion) return raw
    return n(portion)?.takeIf { it > 0 }?.let(raw::per100)
}

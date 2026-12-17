/*
 * Editor für eine Mahlzeit oder einen Snack.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.daten.loadNutritionTable
import de.oscar.tagesplan.kueche.logik.Currency
import de.oscar.tagesplan.kueche.logik.Facts
import de.oscar.tagesplan.kueche.logik.HistoryRow
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.Ingredients.formatAmount
import de.oscar.tagesplan.kueche.logik.Ingredients.ingredientFrom
import de.oscar.tagesplan.kueche.logik.MealCosts.formatCents
import de.oscar.tagesplan.kueche.logik.MealCosts.mealCost
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.MealLog.formatDay
import de.oscar.tagesplan.kueche.logik.MealLog.parseDay
import de.oscar.tagesplan.kueche.logik.MealRecord
import de.oscar.tagesplan.kueche.logik.Nutrient
import de.oscar.tagesplan.kueche.logik.NutritionRules.cookedKcal
import de.oscar.tagesplan.kueche.logik.NutritionRules.nutrientsOf
import de.oscar.tagesplan.kueche.logik.Pantry.adjustAmount
import java.time.LocalDate

/**
 * Ein Eintrag zum Ändern (oder, mit [row] null, zum Nachtragen). Das Speichern rechnet Vorrat, Preis und Kalorien neu.
 *
 * @param row Zeile
 * @param store zugehöriger Speicher
 * @param onDone wird nach Abschluss aufgerufen
 * @param onCancel wird beim Abbrechen aufgerufen
 * @param preset vorgewählter Tag und Mahlzeit
 */
@Composable
internal fun HistoryEditor(row: HistoryRow?, store: MealStore, onDone: () -> Unit, onCancel: () -> Unit, preset: Pair<LocalDate, Meal>? = null) {
    val context = LocalContext.current
    val kitchen = remember { KitchenStore(context) }
    val table = remember { loadNutritionTable(context) }
    val facts = remember { kitchen.facts }
    val dishes = remember { kitchen.dishes }
    val old = row?.record
    val oldSnack = row?.snack
    // Mahlzeit oder Snack
    var kind by remember(row) { mutableStateOf(oldSnack?.let { EntryKind.Snack } ?: old?.let { r -> EntryKind.entries.first { it.meal == r.meal } } ?: EntryKind.entries.firstOrNull { it.meal != null && it.meal == preset?.second } ?: EntryKind.Lunch) }
    // true = auswärts gegessen
    var away by remember(row) { mutableStateOf(old?.away ?: false) }
    // Eingabe Datum
    var dayText by remember(row) { mutableStateOf(formatDay(row?.day ?: preset?.first ?: LocalDate.now())) }
    // Eingabe Uhrzeit
    var timeText by remember(row) { mutableStateOf(row?.time?.let(::formatClock).orEmpty()) }
    // Ein Name für beide Arten: beim Umschalten geht nichts verloren.
    var name by remember(row) { mutableStateOf(old?.dish.orEmpty()) }
    // Nährwerte, für die es kein eigenes Feld gibt; bleiben beim Speichern erhalten
    var extras by remember(row) { mutableStateOf(old?.takeIf { it.away }?.facts?.nutrients.orEmpty()) }
    // Eingabe Gewicht
    var gramsText by remember(row) { mutableStateOf(old?.grams?.toString().orEmpty()) }
    // Zutaten als (Name, Menge mit Einheit) zum Tippen, wie im Rezept-Editor.
    var lines by remember(row) { mutableStateOf(old?.takeIf { !it.away }?.let(store::eatenOf).orEmpty().map { it.name to amountText(it) }) }
    // Eingabe: weitere Zutat
    var newName by remember(row) { mutableStateOf("") }
    // Eingabe: ihre Menge
    var newAmount by remember(row) { mutableStateOf("") }
    // Eingabe Kalorien
    var kcalText by remember(row) { mutableStateOf((old?.kcal ?: oldSnack?.kcal)?.toString().orEmpty()) }
    // Eingabe Preis
    var priceText by remember(row) { mutableStateOf((old?.cents ?: oldSnack?.cents)?.let { formatCents(it) }.orEmpty()) }
    // Eingabe Eiweiß
    var protein by remember(row) { mutableStateOf(old?.facts?.nutrients?.get(Nutrient.Protein)?.let(::formatAmount).orEmpty()) }
    // Eingabe Fett
    var fat by remember(row) { mutableStateOf(old?.facts?.fat?.let(::formatAmount).orEmpty()) }
    // Eingabe Kohlenhydrate
    var carbs by remember(row) { mutableStateOf(old?.facts?.carbs?.let(::formatAmount).orEmpty()) }
    // Eingabe Ballaststoffe
    var fiber by remember(row) { mutableStateOf(old?.facts?.nutrients?.get(Nutrient.Fiber)?.let(::formatAmount).orEmpty()) }
    // Meldung bei ungültiger Eingabe
    var error by remember(row) { mutableStateOf<String?>(null) }
    // true = Löschen einmal getippt
    var armed by remember(row) { mutableStateOf(false) }

    /**
     * Liest die Zutatenzeilen; unlesbare fallen weg.
     *
     * @param list Zeilen aus Name und Mengentext
     * @return Zutaten
     */
    fun parsed(list: List<Pair<String, String>>) = list.mapNotNull { (n, t) -> ingredientFrom(n, t) }

    /**
     * Selbst gekocht: Kalorien und Preis folgen den Mengen (danach von Hand änderbar).
     *
     * @param list Zeilen aus Name und Mengentext
     */
    fun recalc(list: List<Pair<String, String>>) {
        lines = list
        val items = parsed(list)
        kcalText = cookedKcal(items, table, facts)?.toString().orEmpty()
        priceText = mealCost(items, store.prices).cents?.let { formatCents(it) }.orEmpty()
    }

    Column(Modifier.fillMaxWidth().background(Ink.Surface, RoundedCornerShape(4.dp)).border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp)).padding(18.dp)) {
        Label(if (row == null) "Nachtragen" else "Eintrag ändern", color = BlockColors.Yellow)
        Field("Datum (TT.MM.JJJJ)", dayText, { dayText = it.take(10) }, KeyboardType.Number, mono = true)
        Field("Uhrzeit (HH:MM, leer = unbekannt)", timeText, { timeText = it.take(5) }, KeyboardType.Number, mono = true)
        if (row == null) SortChips(EntryKind.entries, kind, { it.label }, title = "Art") { kind = it }
        else if (old != null) SortChips(EntryKind.entries.filter { it.meal != null }, kind, { it.label }, title = "Art") { kind = it }
        if (kind != EntryKind.Snack) {
            SortChips(listOf(false, true), away, { if (it) "Auswärts" else "Selbst gekocht" }, title = "Wo") { away = it }
        }
        if (kind != EntryKind.Snack && away) {
            NutritionSearch(name, onName = { name = it }) { f, grams ->
                /**
                 * Zahl als Feldtext, fehlend = leer.
                 *
                 * @param v Wert
                 * @return Text
                 */
                fun text(v: Double?) = v?.let(::formatAmount).orEmpty()
                kcalText = f.kcal?.let { Math.round(it).toString() }.orEmpty()
                protein = text(f.nutrients[Nutrient.Protein]); fat = text(f.fat); carbs = text(f.carbs); fiber = text(f.nutrients[Nutrient.Fiber])
                gramsText = Math.round(grams).toString()
                extras = f.nutrients
            }
        }
        if (kind != EntryKind.Snack && !away) {
            Field("Name", name, { name = it.take(60) })
            Label("Rezept übernehmen")
            dishes.forEach { d ->
                Choice(d.name, d.name == name, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    name = d.name
                    recalc(d.ingredients.map { it.name to amountText(it) })
                }
            }
            Spacer(Modifier.height(14.dp))
            lines.forEachIndexed { i, (name, text) ->
                Field("$name (Menge)", text, { new -> recalc(lines.toMutableList().also { it[i] = name to new }) })
                val item = ingredientFrom(name, text)
                Row {
                    item?.amount?.let { amount ->
                        /**
                         * Ändert die Menge einer Zutat um Schritte.
                         *
                         * @param steps Anzahl Schritte, negativ = weniger
                         */
                        fun set(steps: Int) = recalc(lines.toMutableList().also { it[i] = name to amountText(item.copy(amount = adjustAmount(amount, item.unit, steps))) })
                        TextAction("−", Ink.Secondary) { set(-1) }
                        Spacer(Modifier.width(24.dp))
                        TextAction("+", Ink.Secondary) { set(1) }
                    }
                    Spacer(Modifier.weight(1f))
                    TextAction("Entfernen", Ink.Tertiary) { recalc(lines.filterIndexed { k, _ -> k != i }) }
                }
            }
            Field("Weitere Zutat", newName, { newName = it.take(40) })
            Field("Menge (z. B. 2 Scheiben, 150 g)", newAmount, { newAmount = it.take(12) })
            TextAction("+ Zutat", Ink.Primary) {
                if (newName.isNotBlank() && ingredientFrom(newName, newAmount) != null) {
                    recalc(lines + (newName.trim() to newAmount.trim()))
                    newName = ""; newAmount = ""
                }
            }
            NotDeducted(kitchen.pantry, parsed(lines))
            Text("Beim Speichern wird nur der Unterschied zum alten Stand gebucht.", style = Type.RowHint, color = Ink.Tertiary)
        }
        Field("Kalorien (kcal)", kcalText, { kcalText = it.filter(Char::isDigit).take(5) }, KeyboardType.Number, mono = true)
        Field("Preis in ${Currency.symbol}", priceText, { priceText = decimalText(it) }, KeyboardType.Decimal, mono = true)
        if (kind != EntryKind.Snack) {
            Label(if (away) "Nährwerte (optional)" else "Nährwerte von Hand (leer = aus den Zutaten)")
            Spacer(Modifier.height(10.dp))
            Field("Eiweiß (g)", protein, { protein = decimalText(it) }, KeyboardType.Decimal, mono = true)
            Field("Fett (g)", fat, { fat = decimalText(it) }, KeyboardType.Decimal, mono = true)
            Field("Kohlenhydrate (g)", carbs, { carbs = decimalText(it) }, KeyboardType.Decimal, mono = true)
            Field("Ballaststoffe (g)", fiber, { fiber = decimalText(it) }, KeyboardType.Decimal, mono = true)
        }
        if (kind != EntryKind.Snack && away) {
            Field("Gewicht (g, optional)", gramsText, { gramsText = it.filter(Char::isDigit).take(4) }, KeyboardType.Number, mono = true)
        }
        error?.let { Text(it, style = Type.RowHint, color = BlockColors.Red, modifier = Modifier.padding(top = 8.dp)) }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Speichern", BlockColors.Green) {
                val day = parseDay(dayText)
                val time = timeText.takeIf { it.isNotBlank() }?.let(::parseClock)
                val kcal = kcalText.toIntOrNull()
                val cents = priceText.takeIf { it.isNotBlank() }?.let(::parseCents)
                error = when {
                    day == null -> "Datum als TT.MM.JJJJ eingeben."
                    day.isAfter(LocalDate.now()) -> "Das Datum liegt in der Zukunft."
                    timeText.isNotBlank() && time == null -> "Uhrzeit als HH:MM eingeben."
                    priceText.isNotBlank() && cents == null -> "Preis z. B. als 1,29 eingeben."
                    kind != EntryKind.Snack && !away && lines.any { ingredientFrom(it.first, it.second) == null } -> "Menge z. B. als 2 Scheiben oder 150 g eingeben."
                    kind == EntryKind.Snack && (kcal ?: 0) == 0 && (cents ?: 0) == 0 -> "Kalorien oder Preis eingeben."
                    else -> null
                }
                if (error == null && day != null) {
                    if (kind == EntryKind.Snack) {
                        if (oldSnack != null) store.replaceSnack(oldSnack, oldSnack.copy(day = day, time = time, kcal = kcal ?: 0, cents = cents ?: 0))
                        else store.addSnack(kcal ?: 0, cents ?: 0, day, time)
                    } else {
                        val items = parsed(lines)
                        val cost = mealCost(items, store.prices)
                        /**
                         * Liest eine Zahl mit Komma oder Punkt.
                         *
                         * @param t Feldtext
                         * @return Zahl oder null
                         */
                        fun number(t: String) = t.replace(',', '.').toDoubleOrNull()
                        val typed = listOfNotNull(number(protein)?.let { Nutrient.Protein to it }, number(fiber)?.let { Nutrient.Fiber to it }).toMap()
                        // Auswärts auch nur Kalorien festhalten, damit die Online-Schätzung getippte Werte nicht überschreibt.
                        val manual = typed.isNotEmpty() || number(fat) != null || number(carbs) != null || (away && (kcal != null || extras.isNotEmpty()))
                        val base = if (away) extras - Nutrient.Protein - Nutrient.Fiber else nutrientsOf(items, table, facts)
                        val own = Facts(kcal?.toDouble(), number(fat), number(carbs), base + typed)
                        store.saveRecord(
                            old,
                            MealRecord(
                                day, kind.meal!!, away, cents,
                                unknown = if (!away && cents == cost.cents) cost.unknown.size else 0,
                                dish = name.trim().ifEmpty { null },
                                kcal = kcal,
                                facts = own.takeIf { manual && !it.isEmpty },
                                grams = if (away) gramsText.toIntOrNull() else null,
                                time = time,
                            ),
                            items.takeIf { !away && it.isNotEmpty() },
                        )
                    }
                    onDone()
                }
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary, onCancel)
            Spacer(Modifier.weight(1f))
            if (row != null) TextAction(if (armed) "Wirklich löschen" else "Löschen", BlockColors.Red) {
                if (!armed) armed = true
                else {
                    if (oldSnack != null) store.replaceSnack(oldSnack, null) else old?.let(store::deleteRecord)
                    onDone()
                }
            }
        }
        if (kind != EntryKind.Snack) {
            TextAction("Nicht gegessen (Zutaten zurück)", Ink.Secondary) {
                val day = parseDay(dayText)
                if (day == null || day.isAfter(LocalDate.now())) error = "Datum als TT.MM.JJJJ eingeben."
                else {
                    old?.let(store::deleteRecord)
                    store.skip(day, kind.meal!!)
                    onDone()
                }
            }
        }
    }
}

/**
 * Art eines Verlaufseintrags.
 *
 * @property label Beschriftung
 * @property meal Mahlzeit
 */
private enum class EntryKind(val label: String, val meal: Meal?) {
    Breakfast("Frühstück", Meal.Breakfast), Lunch("Mittagessen", Meal.Lunch), Dinner("Abendessen", Meal.Dinner), Snack("Snack", null),
}

/**
 * Lässt nur Ziffern und Trennzeichen zu.
 *
 * @param s Text
 * @return bereinigter Text
 */
private fun decimalText(s: String) = s.filter { it.isDigit() || it == ',' || it == '.' }.take(7)

/**
 * Menge mit Einheit als Feldtext.
 *
 * @param i Zutat
 * @return Text
 */
private fun amountText(i: Ingredient) = listOfNotNull(i.amount?.let(::formatAmount), i.unit.ifEmpty { null }).joinToString(" ")

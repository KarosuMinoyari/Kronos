package de.oscar.tagesplan.ui

import de.oscar.tagesplan.logic.Currency
import de.oscar.tagesplan.logic.formatCents
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.foundation.shape.RoundedCornerShape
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
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.data.MealStore
import de.oscar.tagesplan.data.loadNutritionTable
import de.oscar.tagesplan.logic.HistoryRow
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.Meal
import de.oscar.tagesplan.logic.MealRecord
import de.oscar.tagesplan.logic.Nutrient
import de.oscar.tagesplan.logic.adjustAmount
import de.oscar.tagesplan.logic.formatAmount
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.formatDay
import de.oscar.tagesplan.logic.formatEuro
import de.oscar.tagesplan.logic.historyRows
import de.oscar.tagesplan.logic.cookedKcal
import de.oscar.tagesplan.logic.mealCost
import de.oscar.tagesplan.logic.parseCents
import de.oscar.tagesplan.logic.parseClock
import de.oscar.tagesplan.logic.parseDay
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY_TITLE = DateTimeFormatter.ofPattern("EEEE, d. MMMM yyyy", Locale.GERMAN)

/** Kleines Listen-Symbol neben dem Recap-Symbol oben rechts in der Küchen-Übersicht. */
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

/** Alle Mahlzeiten und Snacks nach Tagen, neueste zuerst; Antippen ändert, „Nachtragen“ fügt Fehlendes hinzu. */
@Composable
internal fun MealHistoryScreen(onClose: () -> Unit, onChanged: () -> Unit) {
    val context = LocalContext.current
    val store = remember { MealStore(context) }
    var version by remember { mutableIntStateOf(0) }
    var editing by remember { mutableStateOf<HistoryRow?>(null) }
    var adding by remember { mutableStateOf(false) }
    val rows = remember(version) { historyRows(store.records, store.snacks) }
    val done = { editing = null; adding = false; version++; onChanged() }

    FullScreen("Mahlzeiten-Verlauf", onClose) {
        if (editing != null || adding) {
            item { HistoryEditor(editing, store, done) { editing = null; adding = false } }
            return@FullScreen
        }
        item {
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

/** Eine Zeile des Verlaufs (auch in der Küchen-Übersicht für heute). */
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

private enum class EntryKind(val label: String, val meal: Meal?) {
    Breakfast("Frühstück", Meal.Breakfast), Lunch("Mittagessen", Meal.Lunch), Dinner("Abendessen", Meal.Dinner), Snack("Snack", null),
}

private fun decimalText(s: String) = s.filter { it.isDigit() || it == ',' || it == '.' }.take(7)

/** Ein Eintrag zum Ändern (oder, mit [row] null, zum Nachtragen). Das Speichern rechnet Vorrat, Preis und Kalorien neu. */
@Composable
internal fun HistoryEditor(row: HistoryRow?, store: MealStore, onDone: () -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val kitchen = remember { KitchenStore(context) }
    val table = remember { loadNutritionTable(context) }
    val facts = remember { kitchen.facts }
    val dishes = remember { kitchen.dishes }
    val old = row?.record
    val oldSnack = row?.snack
    var kind by remember(row) { mutableStateOf(oldSnack?.let { EntryKind.Snack } ?: old?.let { r -> EntryKind.entries.first { it.meal == r.meal } } ?: EntryKind.Lunch) }
    var away by remember(row) { mutableStateOf(old?.away ?: false) }
    var dayText by remember(row) { mutableStateOf(formatDay(row?.day ?: LocalDate.now())) }
    var timeText by remember(row) { mutableStateOf(row?.time?.let(::formatClock).orEmpty()) }
    var dishName by remember(row) { mutableStateOf(old?.dish.takeIf { old?.away != true }) }
    var awayName by remember(row) { mutableStateOf(old?.dish.takeIf { old?.away == true }.orEmpty()) }
    var gramsText by remember(row) { mutableStateOf(old?.grams?.toString().orEmpty()) }
    var amounts by remember(row) { mutableStateOf(old?.takeIf { !it.away }?.used.orEmpty()) }
    var kcalText by remember(row) { mutableStateOf((old?.kcal ?: oldSnack?.kcal)?.toString().orEmpty()) }
    var priceText by remember(row) { mutableStateOf((old?.cents ?: oldSnack?.cents)?.let { formatCents(it) }.orEmpty()) }
    var protein by remember(row) { mutableStateOf(old?.facts?.nutrients?.get(Nutrient.Protein)?.let(::formatAmount).orEmpty()) }
    var fat by remember(row) { mutableStateOf(old?.facts?.fat?.let(::formatAmount).orEmpty()) }
    var carbs by remember(row) { mutableStateOf(old?.facts?.carbs?.let(::formatAmount).orEmpty()) }
    var fiber by remember(row) { mutableStateOf(old?.facts?.nutrients?.get(Nutrient.Fiber)?.let(::formatAmount).orEmpty()) }
    var error by remember(row) { mutableStateOf<String?>(null) }
    var armed by remember(row) { mutableStateOf(false) }

    /** Selbst gekocht: Kalorien und Preis folgen den Mengen (danach von Hand änderbar). */
    fun recalc(list: List<Ingredient>) {
        amounts = list
        kcalText = cookedKcal(list, table, facts)?.toString().orEmpty()
        priceText = mealCost(list, store.prices).cents?.let { formatCents(it) }.orEmpty()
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
        if (kind != EntryKind.Snack && !away) {
            Label("Rezept")
            dishes.forEach { d ->
                Choice(d.name, d.name == dishName, Modifier.fillMaxWidth().padding(top = 8.dp)) {
                    dishName = d.name
                    recalc(d.ingredients)
                }
            }
            if (dishes.none { it.name == dishName } && dishName != null) Text("Rezept: $dishName", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(top = 8.dp))
            amounts.forEachIndexed { i, ing ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ing.name, style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                    val a = ing.amount
                    if (a == null) Text("nach Gefühl", style = Type.RowHint, color = Ink.Tertiary)
                    else {
                        fun set(steps: Int) = recalc(amounts.toMutableList().also { it[i] = ing.copy(amount = adjustAmount(a, ing.unit, steps)) })
                        TextAction("−", Ink.Secondary) { set(-1) }
                        Text("${formatAmount(a)} ${ing.unit}".trimEnd(), style = Type.Clock, color = Ink.Primary, modifier = Modifier.padding(horizontal = 14.dp))
                        TextAction("+", Ink.Secondary) { set(1) }
                    }
                }
            }
            Text("Beim Speichern geht die alte Menge zurück in den Vorrat, die neue wird abgezogen.", style = Type.RowHint, color = Ink.Tertiary)
        }
        if (kind == EntryKind.Snack || !away) Field("Kalorien (kcal)", kcalText, { kcalText = it.filter(Char::isDigit).take(5) }, KeyboardType.Number, mono = true)
        Field("Preis in ${Currency.symbol}", priceText, { priceText = decimalText(it) }, KeyboardType.Decimal, mono = true)
        if (kind != EntryKind.Snack && away) {
            Field("Name des Gerichts", awayName, { awayName = it.take(60) })
            Field("Gewicht (g, optional)", gramsText, { gramsText = it.filter(Char::isDigit).take(4) }, KeyboardType.Number, mono = true)
            Text(
                old?.facts?.let { f -> "Nährwerte: " + listOfNotNull(f.kcal?.let { "${Math.round(it)} kcal" }, f.nutrients.size.takeIf { it > 0 }?.let { "$it weitere" }).joinToString(", ") + " (Foto oder Online-Schätzung)." }
                    ?: "Keine Nährwerte. Sie kommen nur vom Foto oder per Online-Schätzung in der Küche.",
                style = Type.RowHint, color = Ink.Tertiary,
            )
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
                    kind == EntryKind.Snack && (kcal ?: 0) == 0 && (cents ?: 0) == 0 -> "Kalorien oder Preis eingeben."
                    else -> null
                }
                if (error == null && day != null) {
                    if (kind == EntryKind.Snack) {
                        if (oldSnack != null) store.replaceSnack(oldSnack, oldSnack.copy(day = day, time = time, kcal = kcal ?: 0, cents = cents ?: 0))
                        else store.addSnack(kcal ?: 0, cents ?: 0, day, time)
                    } else {
                        val cost = mealCost(amounts, store.prices)
                        store.saveRecord(
                            old,
                            MealRecord(
                                day, kind.meal!!, away, cents,
                                unknown = if (!away && cents == cost.cents) cost.unknown.size else 0,
                                dish = if (away) awayName.trim().ifEmpty { null } else dishName,
                                kcal = if (away) old?.kcal else kcal,
                                facts = if (away) old?.facts else null,
                                grams = if (away) gramsText.toIntOrNull() else null,
                                time = time,
                            ),
                            amounts.takeIf { !away && it.isNotEmpty() },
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
    }
}

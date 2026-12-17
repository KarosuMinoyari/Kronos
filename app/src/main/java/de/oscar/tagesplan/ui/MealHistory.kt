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
import de.oscar.tagesplan.logic.Facts
import de.oscar.tagesplan.logic.ingredientFrom
import de.oscar.tagesplan.logic.nutrientsOf
import de.oscar.tagesplan.logic.weekStart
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

private val WEEKDAY = DateTimeFormatter.ofPattern("EE", Locale.GERMAN)
private val SHORT_DATE = DateTimeFormatter.ofPattern("d.M.", Locale.GERMAN)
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
    var preset by remember { mutableStateOf<Pair<LocalDate, Meal>?>(null) }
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

/** Woche als Tabelle: je Tag Frühstück, Mittag, Abend. Antippen ändert oder trägt nach. */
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
internal fun HistoryEditor(row: HistoryRow?, store: MealStore, onDone: () -> Unit, onCancel: () -> Unit, preset: Pair<LocalDate, Meal>? = null) {
    val context = LocalContext.current
    val kitchen = remember { KitchenStore(context) }
    val table = remember { loadNutritionTable(context) }
    val facts = remember { kitchen.facts }
    val dishes = remember { kitchen.dishes }
    val old = row?.record
    val oldSnack = row?.snack
    var kind by remember(row) { mutableStateOf(oldSnack?.let { EntryKind.Snack } ?: old?.let { r -> EntryKind.entries.first { it.meal == r.meal } } ?: EntryKind.entries.firstOrNull { it.meal != null && it.meal == preset?.second } ?: EntryKind.Lunch) }
    var away by remember(row) { mutableStateOf(old?.away ?: false) }
    var dayText by remember(row) { mutableStateOf(formatDay(row?.day ?: preset?.first ?: LocalDate.now())) }
    var timeText by remember(row) { mutableStateOf(row?.time?.let(::formatClock).orEmpty()) }
    // Ein Name für beide Arten: beim Umschalten geht nichts verloren.
    var name by remember(row) { mutableStateOf(old?.dish.orEmpty()) }
    var extras by remember(row) { mutableStateOf(old?.takeIf { it.away }?.facts?.nutrients.orEmpty()) }
    var gramsText by remember(row) { mutableStateOf(old?.grams?.toString().orEmpty()) }
    // Zutaten als (Name, Menge mit Einheit) zum Tippen, wie im Rezept-Editor.
    var lines by remember(row) { mutableStateOf(old?.takeIf { !it.away }?.let(store::eatenOf).orEmpty().map { it.name to amountText(it) }) }
    var newName by remember(row) { mutableStateOf("") }
    var newAmount by remember(row) { mutableStateOf("") }
    var kcalText by remember(row) { mutableStateOf((old?.kcal ?: oldSnack?.kcal)?.toString().orEmpty()) }
    var priceText by remember(row) { mutableStateOf((old?.cents ?: oldSnack?.cents)?.let { formatCents(it) }.orEmpty()) }
    var protein by remember(row) { mutableStateOf(old?.facts?.nutrients?.get(Nutrient.Protein)?.let(::formatAmount).orEmpty()) }
    var fat by remember(row) { mutableStateOf(old?.facts?.fat?.let(::formatAmount).orEmpty()) }
    var carbs by remember(row) { mutableStateOf(old?.facts?.carbs?.let(::formatAmount).orEmpty()) }
    var fiber by remember(row) { mutableStateOf(old?.facts?.nutrients?.get(Nutrient.Fiber)?.let(::formatAmount).orEmpty()) }
    var error by remember(row) { mutableStateOf<String?>(null) }
    var armed by remember(row) { mutableStateOf(false) }

    fun parsed(list: List<Pair<String, String>>) = list.mapNotNull { (n, t) -> ingredientFrom(n, t) }

    /** Selbst gekocht: Kalorien und Preis folgen den Mengen (danach von Hand änderbar). */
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

private fun amountText(i: Ingredient) = listOfNotNull(i.amount?.let(::formatAmount), i.unit.ifEmpty { null }).joinToString(" ")

package de.oscar.tagesplan.ui

import de.oscar.tagesplan.logic.Currency
import de.oscar.tagesplan.logic.HistoryRow
import de.oscar.tagesplan.logic.historyRows
import de.oscar.tagesplan.logic.ReceiptReview
import de.oscar.tagesplan.logic.parseReceiptOcr
import de.oscar.tagesplan.scan.OnlineFacts
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.layout.BoxScope
import de.oscar.tagesplan.logic.Meal as MealKind
import de.oscar.tagesplan.logic.formatCents
import de.oscar.tagesplan.logic.Facts
import de.oscar.tagesplan.logic.estimatedNames
import de.oscar.tagesplan.logic.factsKey
import de.oscar.tagesplan.logic.Food
import de.oscar.tagesplan.logic.Meal
import de.oscar.tagesplan.logic.MealRecord
import de.oscar.tagesplan.logic.mealCost
import de.oscar.tagesplan.logic.kcalOf
import de.oscar.tagesplan.logic.snackKcal
import de.oscar.tagesplan.logic.fillKcal
import de.oscar.tagesplan.logic.shortages
import de.oscar.tagesplan.logic.shortageText
import de.oscar.tagesplan.logic.mealAverage
import de.oscar.tagesplan.logic.priceAmount
import de.oscar.tagesplan.logic.priceLabel
import de.oscar.tagesplan.logic.formatEuro
import de.oscar.tagesplan.logic.parseCents
import de.oscar.tagesplan.data.loadNutritionTable
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.rememberCoroutineScope
import kotlinx.coroutines.launch
import de.oscar.tagesplan.logic.KitchenPage
import de.oscar.tagesplan.logic.stapleShare
import de.oscar.tagesplan.data.MealStore
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import de.oscar.tagesplan.data.ViewStore
import de.oscar.tagesplan.logic.DishSort
import de.oscar.tagesplan.logic.sortDishes
import de.oscar.tagesplan.logic.sortPantry
import androidx.compose.foundation.lazy.items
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
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.logic.Dish
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.addToPantry
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.formatIngredient
import de.oscar.tagesplan.logic.newDishId
import de.oscar.tagesplan.logic.parseClock
import de.oscar.tagesplan.logic.parseIngredient
import de.oscar.tagesplan.logic.shoppingList
import de.oscar.tagesplan.logic.usedUp
import de.oscar.tagesplan.logic.Stock
import de.oscar.tagesplan.logic.adjustAmount
import de.oscar.tagesplan.logic.formatAmount
import de.oscar.tagesplan.logic.isLow
import de.oscar.tagesplan.logic.newlyLow
import de.oscar.tagesplan.logic.replaceInPantry
import de.oscar.tagesplan.logic.restockList
import de.oscar.tagesplan.logic.setStock
import de.oscar.tagesplan.logic.ingredientFrom
import de.oscar.tagesplan.logic.Nutrient
import androidx.compose.foundation.layout.Arrangement
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate

/**
 * Küche (seit 1.40.0): drei Wisch-Seiten. Übersicht (Mangel-Hinweis, Kalorien heute, Netzdiagramm der Woche, Ø je
 * Mahlzeit, Recap), Rezepte (Zutaten, Kalorien, Preis) und Vorrat mit der Einkaufsliste als Vollbild. Gekocht wird
 * über die Essens-Auswahl (Heute und Sperrbildschirm).
 */
@Composable
fun KitchenScreen(today: LocalDate, active: Boolean, motion: Boolean, onChange: () -> Unit) {
    val context = LocalContext.current
    val store = remember { KitchenStore(context) }
    val view = remember { ViewStore(context) }
    val mealStore = remember { MealStore(context) }
    val table = remember { loadNutritionTable(context) }
    var pantry by remember { mutableStateOf(store.pantry) }
    var dishes by remember { mutableStateOf(store.dishes) }
    var meals by remember { mutableStateOf(store.cookedMeals) }
    var facts by remember { mutableStateOf(store.facts) }
    var records by remember { mutableStateOf(fillKcal(mealStore.records, table, facts)) }
    var prices by remember { mutableStateOf(mealStore.prices) }
    var snacks by remember { mutableStateOf(mealStore.snacks) }
    var extra by remember { mutableStateOf(store.extraShopping) }
    var dishSort by remember { mutableStateOf(view.dishSort) }
    var edited by remember { mutableStateOf<Dish?>(null) }
    var openDishes by rememberSaveable { mutableStateOf(setOf<String>()) }
    var openPantry by rememberSaveable { mutableStateOf<String?>(null) }
    var priced by remember { mutableStateOf<Ingredient?>(null) }
    var showShopping by rememberSaveable { mutableStateOf(false) }
    var showRecap by rememberSaveable { mutableStateOf(false) }
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val receipt = remember { ReceiptState() }
    val nutritionOn = remember { store.nutritionOn }
    val refs = remember { store.nutrientRefs }
    var histVersion by remember { mutableStateOf(0) }
    var editingRow by remember { mutableStateOf<HistoryRow?>(null) }
    var showBon by rememberSaveable { mutableStateOf(false) }
    var addingItem by rememberSaveable { mutableStateOf(false) }
    var onlineBusy by remember { mutableStateOf(false) }
    var onlineMsg by remember { mutableStateOf<String?>(null) }

    // Vorrat, Mahlzeiten und Protokoll neu lesen (Sperrbildschirm-Karte, Verlauf und Bearbeiten ändern sie).
    val reload = {
        pantry = store.pantry
        meals = store.cookedMeals
        facts = store.facts
        records = fillKcal(mealStore.records, table, facts)
        extra = store.extraShopping
        snacks = mealStore.snacks
        histVersion++
    }
    // Die Sperrbildschirm-Karte kann inzwischen gekocht haben: beim Zurückkehren neu laden.
    LaunchedEffect(active) { if (active) reload() }
    // Kassenbon-Foto vom Kamera-Knopf im Vorrat: Posten als Karteikarten zum Bestätigen.
    val billScanner = rememberTextScanner(true, "Keine Posten erkannt. Bon flach, gerade und gut beleuchtet?", { parseReceiptOcr(it).takeIf { l -> l.isNotEmpty() } }, requirePermission = true, receipt = true) { lines ->
        receipt.load(lines, store.receiptNames)
        showBon = true
    }
    LaunchedEffect(RecapRequest.pending) {
        if (RecapRequest.pending) {
            showRecap = true
            RecapRequest.pending = false
        }
    }

    val shopping = shoppingList(dishes, pantry, store.threshold, null, extra)
    val onList = shopping.map { it.name.lowercase() }.toSet()
    val restock = restockList(pantry).map { it.name.lowercase() }.toSet()
    val preferred = pantry.map { it.name } + dishes.flatMap { d -> d.ingredients.map { it.name } }
    val setPantry = { p: List<Ingredient> ->
        KitchenReminder.notifyLow(context, newlyLow(pantry, p))
        pantry = p
        store.pantry = p
        onChange()
    }
    val setDishes = { d: List<Dish> -> dishes = d; store.dishes = d; onChange() }
    val setExtra = { e: List<Ingredient> -> extra = e; store.extraShopping = e; onChange() }
    val addFood = { f: Food -> setExtra(extra + Ingredient(f.name)) }
    val bought = { item: Ingredient ->
        setPantry(addToPantry(pantry, listOf(item)))
        setExtra(extra.filter { it.name.lowercase() != item.name.lowercase() })
    }
    val setFacts = { oldName: String, newName: String, f: Facts? ->
        val rest = facts - factsKey(oldName)
        facts = if (f != null) rest + (factsKey(newName) to f) else rest
        store.facts = facts
    }
    val setPrice = { item: Ingredient, cents: Int -> mealStore.setPrice(item, cents); prices = mealStore.prices }

    val pager = rememberPagerState(initialPage = view.kitchenPage.coerceIn(0, KitchenPage.entries.lastIndex)) { KitchenPage.entries.size }
    LaunchedEffect(pager.currentPage) { view.kitchenPage = pager.currentPage }
    val scope = rememberCoroutineScope()

    Box(Modifier.fillMaxSize()) {
    Column(Modifier.fillMaxSize()) {
        // Seitenanzeige, auch antippbar.
        Row(Modifier.fillMaxWidth().padding(horizontal = 28.dp)) {
            KitchenPage.entries.forEach { p ->
                val selected = pager.currentPage == p.ordinal
                Column(
                    Modifier.weight(1f).selectable(selected, role = Role.Tab) { scope.launch { pager.animateScrollToPage(p.ordinal) } },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    Box(Modifier.heightIn(min = 44.dp), contentAlignment = Alignment.Center) { Label(p.label, color = if (selected) Ink.Primary else Ink.Tertiary) }
                    Box(Modifier.fillMaxWidth().height(2.dp).background(if (selected) BlockColors.Coral else Ink.Hairline))
                }
            }
        }
        HorizontalPager(pager, Modifier.weight(1f)) { page ->
            Box(Modifier.fillMaxSize()) {
            Column(Modifier.fillMaxSize()) {
                LazyColumn(Modifier.weight(1f).fillMaxWidth(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, bottom = 32.dp)) {
                    when (KitchenPage.entries[page]) {
                        KitchenPage.Overview -> item {
                            val short = shortages(pantry, meals, today)
                            Row(Modifier.fillMaxWidth().padding(top = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                                val missing = short.filter { it.lowercase() !in onList }
                                val add = if (missing.isEmpty()) Modifier
                                else Modifier.clickable(onClickLabel = "Auf die Einkaufsliste") { setExtra(extra + missing.map { Ingredient(it) }) }
                                Column(Modifier.weight(1f).then(add)) {
                                    shortageText(short)?.let {
                                        Text(it, style = Type.RowTitle, color = BlockColors.Red)
                                        Text(if (missing.isEmpty()) "Steht auf der Einkaufsliste ✓" else "Antippen: auf die Einkaufsliste", style = Type.RowHint, color = Ink.Tertiary)
                                    }
                                }
                                HistoryIcon { showHistory = true }
                                RecapIcon { showRecap = true }
                            }
                            KcalBar(records.filter { it.day == today }, snackKcal(snacks, today), store.kcalGoal)
                            val todayRows = remember(histVersion, today) { historyRows(mealStore.records, mealStore.snacks).filter { it.day == today } }
                            Header("Heute gegessen", "${todayRows.size}")
                            todayRows.forEach { r -> HistoryLine(r) { editingRow = r } }
                            if (todayRows.isEmpty()) Text("Noch nichts eingetragen.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp))
                            Spacer(Modifier.height(8.dp))
                            TextAction(if (onlineBusy) "Schätzt …" else "Nährwerte online schätzen", BlockColors.Cyan) {
                                if (!onlineBusy) scope.launch {
                                    onlineBusy = true
                                    onlineMsg = null
                                    // Alle auswärts gegessenen Gerichte der Woche mit Namen, denen Nährstoffe fehlen (nur Kalorien reicht nicht); nur der Name geht ins Netz.
                                    val todo = mealStore.records.filter { it.away && it.facts?.nutrients.isNullOrEmpty() && !it.dish.isNullOrBlank() && it.day.isAfter(today.minusDays(7)) }
                                    var ok = 0
                                    todo.forEach { r -> OnlineFacts.estimate(r.dish!!, r.grams?.toDouble())?.let { mealStore.setEstimate(r, it); ok++ } }
                                    onlineMsg = if (todo.isEmpty()) "Nichts zu schätzen: nur auswärts gegessene Gerichte mit Namen, denen Nährwerte fehlen (letzte 7 Tage)." else "$ok von ${todo.size} geschätzt." + if (ok < todo.size) " Der Rest: keine Treffer oder kein Netz." else ""
                                    reload()
                                    onChange()
                                    onlineBusy = false
                                }
                            }
                            Text(onlineMsg ?: "Hebt die Lokal-Regel nur für diesen Knopfdruck auf: der Name des Gerichts geht an Open Food Facts. Selbst gekocht wird aus den Zutaten gerechnet (plus 10 % für Öl).", style = Type.RowHint, color = Ink.Tertiary)
                            if (nutritionOn) {
                                Header("Nährwerte", "diese Woche")
                                NutritionOverview(meals, today, table, refs, preferred, onList, motion, facts, records, store.kcalGoal, addFood)
                            }
                            Spacer(Modifier.height(32.dp))
                            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                                Meal.entries.forEach { m ->
                                    val average = mealAverage(records, m, today, store.averageDays)
                                    Column(
                                        Modifier.weight(1f).background(Ink.Surface, RoundedCornerShape(4.dp))
                                            .border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp)).padding(10.dp),
                                        horizontalAlignment = Alignment.CenterHorizontally,
                                    ) {
                                        Label(m.todoLabel)
                                        Spacer(Modifier.height(8.dp))
                                        Text(average.kcal?.let { "$it kcal" } ?: "–", style = Type.Clock, color = Ink.Primary, maxLines = 1)
                                        Text(average.cents?.let(::formatEuro) ?: "–", style = Type.Clock, color = Ink.Secondary, maxLines = 1)
                                    }
                                }
                            }
                            Text("Ø der letzten ${store.averageDays} Tage", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(top = 6.dp))
                        }
                        KitchenPage.Recipes -> {
                            item {
                                Header("Rezepte", "${dishes.size}")
                                TextAction("+ Rezept", BlockColors.Green) { edited = Dish(newDishId(dishes), "", emptyList(), 20) }
                                if (dishes.isNotEmpty()) SortChips(DishSort.entries, dishSort, { it.label }) { dishSort = it; view.dishSort = it }
                                edited?.takeIf { draft -> dishes.none { it.id == draft.id } }?.let { draft ->
                                    DishEditor(draft, onSave = { setDishes(dishes + it); edited = null }, onDelete = { edited = null }, onCancel = { edited = null })
                                }
                                if (dishes.isEmpty()) Text("Noch keine Rezepte.", style = Type.RowHint, color = Ink.Tertiary)
                            }
                            items(sortDishes(dishes, dishSort, pantry), key = { "dish:" + it.id }) { dish ->
                                if (edited?.id == dish.id) {
                                    DishEditor(
                                        dish,
                                        onSave = { d -> setDishes(dishes.map { if (it.id == d.id) d else it }); edited = null },
                                        onDelete = { setDishes(dishes.filter { it.id != dish.id }); edited = null },
                                        onCancel = { edited = null },
                                    )
                                } else {
                                    CheckRow(
                                        dish.name,
                                        hint = "${dish.cookMinutes} Min",
                                        checked = null,
                                        action = "BEARBEITEN" to { edited = dish },
                                        below = if (dish.id in openDishes) ({
                                            Column(Modifier.padding(bottom = 12.dp)) {
                                                dish.ingredients.forEach { Text(formatIngredient(it), style = Type.RowHint, color = Ink.Secondary) }
                                                if (dish.ingredients.isEmpty()) Text("Keine Zutaten.", style = Type.RowHint, color = Ink.Tertiary)
                                            }
                                        }) else null,
                                        onCheck = { openDishes = if (dish.id in openDishes) openDishes - dish.id else openDishes + dish.id },
                                    )
                                }
                            }
                        }
                        KitchenPage.Pantry -> {
                            item {
                                Header("Vorrat", "${pantry.size}")
                                if (pantry.isEmpty()) Text("Noch leer. Der Vorrat wächst auch mit jedem abgehakten Einkauf.", style = Type.RowHint, color = Ink.Tertiary)
                            }
                            val sorted = sortPantry(pantry).sortedWith(compareBy({ it.category.isEmpty() }, { it.category.lowercase() }))
                            val grouped = sorted.any { it.category.isNotEmpty() }
                            items(sorted.size, key = { "pantry:" + sorted[it].name }) { index ->
                                val item = sorted[index]
                                if (grouped && item.category != sorted.getOrNull(index - 1)?.category) {
                                    Spacer(Modifier.height(16.dp))
                                    Label(item.category.ifEmpty { "Ohne Kategorie" })
                                }
                                if (openPantry == item.name) {
                                    PantryEditor(
                                        item,
                                        others = pantry.filter { it.name != item.name }.map { it.name.lowercase() },
                                        prices = prices,
                                        facts = facts[factsKey(item.name)],
                                        table = table,
                                        onSave = { changed, cents, own ->
                                            setPantry(replaceInPantry(pantry, item.name, changed))
                                            setFacts(item.name, changed.name, own)
                                            cents?.let { setPrice(changed.copy(amount = priceAmount(changed.unit)), it) }
                                            openPantry = null
                                        },
                                        onStock = { setPantry(setStock(pantry, item.name, it)) },
                                        onRemove = { setPantry(usedUp(pantry, item.name)); openPantry = null },
                                        onClose = { openPantry = null },
                                    )
                                } else {
                                    PantryRow(
                                        item,
                                        store.dayStart.firstOrNull { it.name == item.name },
                                        onStep = { steps ->
                                            val next = adjustAmount(item.amount ?: 0.0, item.unit, steps)
                                            setPantry(replaceInPantry(pantry, item.name, item.copy(amount = next, stock = null)))
                                        },
                                        onOpen = { openPantry = item.name },
                                    )
                                }
                            }
                        }
                    }
                }
                // Fester Knopf unter der Liste: verdeckt nichts und steht über der Tastatur.
                if (KitchenPage.entries[page] == KitchenPage.Pantry) {
                    Box(
                        Modifier.fillMaxWidth().padding(horizontal = 28.dp, vertical = 8.dp).height(48.dp)
                            .background(BlockColors.Coral, RoundedCornerShape(4.dp)).clickable(role = Role.Button) { showShopping = true },
                        contentAlignment = Alignment.Center,
                    ) { Label("Einkaufsliste (${shopping.size})", color = Ink.Background) }
                }
            }
            if (KitchenPage.entries[page] == KitchenPage.Pantry) {
                // Runde Knöpfe unten: links Zutat anlegen, rechts Kassenbon fotografieren.
                RoundButton("+", "Zutat hinzufügen", BlockColors.Green, Modifier.align(Alignment.BottomStart).padding(start = 24.dp, bottom = 80.dp)) { addingItem = true }
                Column(Modifier.align(Alignment.BottomEnd).padding(end = 24.dp, bottom = 80.dp), horizontalAlignment = Alignment.End) {
                    billScanner.message?.let { Text(it, style = Type.RowHint, color = BlockColors.Red, modifier = Modifier.padding(bottom = 6.dp)) }
                    RoundButton(if (billScanner.busy) "…" else null, "Kassenbon fotografieren", BlockColors.Coral, Modifier) { if (!billScanner.busy) billScanner.camera() }
                }
            }
            }
        }
    }
    ScanOverlay(billScanner)
    }

    if (addingItem) FullScreen("Zutat hinzufügen", { addingItem = false }) {
        item {
            QuickAdd(
                onSave = { item, cents ->
                    setPantry(addToPantry(pantry, listOf(item)))
                    cents?.let { setPrice(item, it) }
                    addingItem = false
                },
                onClose = { addingItem = false },
            )
        }
    }

    if (showBon) FullScreen("Kassenbon", { showBon = false }) {
        item {
            ReceiptEntry(receipt) { line ->
                bought(line.item)
                line.cents?.let { setPrice(line.item, it) }
            }
        }
    }

    editingRow?.let { row ->
        FullScreen("Eintrag ändern", { editingRow = null }) {
            item { HistoryEditor(row, mealStore, onDone = { editingRow = null; reload(); onChange() }, onCancel = { editingRow = null }) }
        }
    }

    if (showShopping) FullScreen("Einkaufsliste", { showShopping = false; priced = null }) {
        item {
            var text by rememberSaveable { mutableStateOf("") }
            var replacing by rememberSaveable { mutableStateOf<String?>(null) }
            Field(if (replacing == null) "Neuer Posten, z. B. „500 g Nudeln“" else "Posten ändern", text, { text = it })
            TextAction(if (replacing == null) "+ Hinzufügen" else "Übernehmen", BlockColors.Green) {
                parseIngredient(text)?.let { item ->
                    setExtra(extra.filter { it.name != replacing && it.name.lowercase() != item.name.lowercase() } + item)
                    text = ""
                    replacing = null
                }
            }
            // Von Hand angelegte Posten lassen sich ändern und löschen, die übrigen ergeben sich aus Vorrat und Rezepten.
            extra.forEach { own ->
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Text(formatIngredient(own), style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.weight(1f))
                    TextAction("Ändern", Ink.Secondary) { text = formatIngredient(own); replacing = own.name }
                    Spacer(Modifier.width(16.dp))
                    TextAction("Löschen", BlockColors.Red) {
                        setExtra(extra.filter { it.name != own.name })
                        if (replacing == own.name) replacing = null
                    }
                }
            }
            Header("Abhaken = im Vorrat", "${shopping.size}")
            if (shopping.isEmpty()) Text("Nichts nötig.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 14.dp))
        }
        items(shopping, key = { "shop:" + it.name }) { item ->
            CheckRow(
                formatIngredient(item),
                hint = if (item.name.lowercase() in restock) "Standardsache, unter der Mindestmenge" else null,
                onCheck = { bought(item); priced = item },
            )
        }
        item {
            priced?.let { p -> PriceAsk(p, onSave = { setPrice(p, it); priced = null }, onSkip = { priced = null }) }
            Spacer(Modifier.height(16.dp))
            ReceiptEntry(receipt) { line ->
                bought(line.item)
                line.cents?.let { setPrice(line.item, it) }
            }
        }
    }

    if (showHistory) MealHistoryScreen(onClose = { showHistory = false }) {
        // Vorrat, Mahlzeiten und Protokoll haben sich geändert: Küche und Heute neu lesen.
        pantry = store.pantry
        meals = store.cookedMeals
        records = fillKcal(mealStore.records, table, facts)
        snacks = mealStore.snacks
        onChange()
    }

    if (showRecap) FullScreen("Wochen-Recap", { showRecap = false }) {
        item {
            RecapContent(records, snacks, store.budgetCents, today, store.averageDays) { monday ->
                if (nutritionOn) NutritionOverview(meals, monday, table, refs, preferred, onList, motion, facts, records, store.kcalGoal, addFood)
            }
        }
    }
}

private val Meal.todoLabel get() = if (this == Meal.Breakfast) "Früh" else if (this == Meal.Lunch) "Mittag" else "Abend"

/** Heute gegessene Kalorien gegen das Tagesziel; neuer Tag = null. */
@Composable
private fun KcalBar(today: List<MealRecord>, snackKcal: Int, goal: Int) {
    val eaten = today.sumOf { it.kcal ?: 0 } + snackKcal
    val unknown = today.count { it.kcal == null }
    Spacer(Modifier.height(16.dp))
    Row {
        Label("Kalorien heute")
        Spacer(Modifier.weight(1f))
        Text("$eaten / $goal kcal", style = Type.Clock, color = Ink.Primary)
    }
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().height(8.dp).background(Ink.Track)) {
        Box(Modifier.fillMaxWidth((eaten.toFloat() / goal).coerceIn(0f, 1f)).height(8.dp).background(if (eaten > goal) BlockColors.Orange else BlockColors.Green))
    }
    if (unknown > 0) Text("$unknown Mahlzeiten ohne Kalorienangabe", style = Type.RowHint, color = Ink.Tertiary)
}

/** Runder Knopf (Linie in [color]); [text] null = Kamera-Symbol. */
@Composable
private fun RoundButton(text: String?, description: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(60.dp).background(Ink.Background, CircleShape).border(1.5.dp, color, CircleShape).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (text != null) Text(text, style = Type.NextTitle, color = color)
        else androidx.compose.foundation.Canvas(Modifier.size(26.dp)) {
            val s = size.minDimension
            val w = 2.dp.toPx()
            drawRoundRect(color, androidx.compose.ui.geometry.Offset(0f, s * 0.24f), androidx.compose.ui.geometry.Size(s, s * 0.66f), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawCircle(color, s * 0.2f, androidx.compose.ui.geometry.Offset(s / 2, s * 0.57f), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawRect(color, androidx.compose.ui.geometry.Offset(s * 0.3f, s * 0.1f), androidx.compose.ui.geometry.Size(s * 0.4f, s * 0.14f))
        }
    }
}

/** Neue Zutat: nur Name, darunter nebeneinander Preis (für die ganze Menge) und Menge (z. B. „500 g“ oder „3“). */
@Composable
private fun QuickAdd(onSave: (Ingredient, Int?) -> Unit, onClose: () -> Unit) {
    var name by remember { mutableStateOf("") }
    var price by remember { mutableStateOf("") }
    var amount by remember { mutableStateOf("") }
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

/** Zeile im Vorrat: Menge, Status, Plus und Minus; Antippen öffnet den Editor. */
@Composable
private fun PantryRow(item: Ingredient, start: Ingredient?, onStep: (Int) -> Unit, onOpen: () -> Unit) {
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

private fun decimal(s: String) = s.filter { it.isDigit() || it == ',' || it == '.' }.take(7)

/** Aus den Feldern (je 100 g oder je Portion) die Nährwerte je 100 g; null, wenn die Portion fehlt. */
private fun currentFacts(kcal: String, fat: String, carbs: String, protein: String, fiber: String, extras: Map<Nutrient, Double>, perPortion: Boolean, portion: String): Facts? {
    fun n(t: String) = t.replace(',', '.').toDoubleOrNull()
    val raw = Facts(n(kcal), n(fat), n(carbs), extras + listOfNotNull(n(protein)?.let { Nutrient.Protein to it }, n(fiber)?.let { Nutrient.Fiber to it }))
    if (!perPortion) return raw
    return n(portion)?.takeIf { it > 0 }?.let(raw::per100)
}

/** Zutat anlegen oder bearbeiten: Name, Menge, Einheit, Kategorie, Mindestmenge, Preis pro Einheit. */
@Composable
private fun PantryEditor(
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
    var name by remember(item) { mutableStateOf(item.name) }
    var amount by remember(item) { mutableStateOf(item.amount?.let(::formatAmount).orEmpty()) }
    var unit by remember(item) { mutableStateOf(item.unit) }
    var category by remember(item) { mutableStateOf(item.category) }
    var staple by remember(item) { mutableStateOf(item.staple) }
    var minimum by remember(item) { mutableStateOf(item.minimum?.let(::formatAmount).orEmpty()) }
    var price by remember(item) { mutableStateOf(before) }
    var error by remember(item) { mutableStateOf<String?>(null) }
    var perPortion by remember(item) { mutableStateOf(false) }
    var portionGrams by remember(item) { mutableStateOf("") }
    var kcalText by remember(item) { mutableStateOf(facts?.kcal?.let(::formatAmount).orEmpty()) }
    var proteinText by remember(item) { mutableStateOf(facts?.nutrients?.get(Nutrient.Protein)?.let(::formatAmount).orEmpty()) }
    var fatText by remember(item) { mutableStateOf(facts?.fat?.let(::formatAmount).orEmpty()) }
    var carbsText by remember(item) { mutableStateOf(facts?.carbs?.let(::formatAmount).orEmpty()) }
    var fiberText by remember(item) { mutableStateOf(facts?.nutrients?.get(Nutrient.Fiber)?.let(::formatAmount).orEmpty()) }
    // Weitere gelesene Werte (Vitamine, Mineralstoffe) und welche Werte vom Foto stammen.
    var extras by remember(item) { mutableStateOf(facts?.nutrients.orEmpty() - Nutrient.Protein - Nutrient.Fiber) }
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
            hint = "Soll immer da sein. Unter der Mindestmenge: Einkaufsliste, Tagesplan und Benachrichtigung.",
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

@Composable
internal fun Header(title: String, right: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Spacer(Modifier.height(40.dp))
        Row {
            Label(title)
            Spacer(Modifier.weight(1f))
            Label(right)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/** Zeile mit eckigem Kästchen ([checked] null = keins), Titel und Hinweis. */
@Composable
private fun CheckRow(
    title: String,
    hint: String?,
    checked: Boolean? = false,
    hintColor: androidx.compose.ui.graphics.Color = Ink.Tertiary,
    action: Pair<String, () -> Unit>? = null,
    below: (@Composable () -> Unit)? = null,
    mark: Boolean = false,
    onCheck: () -> Unit,
) {
    Column(Modifier.clickable(role = Role.Button, onClick = onCheck)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (checked != null) {
                val box = Modifier.size(18.dp)
                val shape = RoundedCornerShape(3.dp)
                Box(if (checked) box.background(BlockColors.Coral, shape) else box.border(1.5.dp, Ink.Tertiary, shape))
                Spacer(Modifier.width(18.dp))
            }
            if (mark) {
                Box(Modifier.size(8.dp).background(BlockColors.Red))
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.RowTitle, color = Ink.Primary)
                hint?.let { Text(it, style = Type.RowHint, color = hintColor) }
            }
            action?.let { (label, onClick) -> TextAction(label, Ink.Secondary, onClick) }
        }
        below?.invoke()
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/** Rezept bearbeiten: Name, Kochzeit, Zutaten mit Richtwert-Mengen (je ein Feld für Zutat und Menge). */
@Composable
internal fun DishEditor(initial: Dish, onSave: (Dish) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var minutes by remember { mutableStateOf(initial.cookMinutes.toString()) }
    // Je Zutat ein Paar (Name, Menge mit Einheit); leere Zeilen zählen nicht.
    var rows by remember {
        mutableStateOf(initial.ingredients.map { i -> i.name to listOfNotNull(i.amount?.let(::formatAmount), i.unit.ifEmpty { null }).joinToString(" ") }.ifEmpty { listOf("" to "") })
    }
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

/** Optionen → Küche: Schwelle der Einkaufsliste und tägliche Erinnerung. */
@Composable
internal fun KitchenSettings(): Boolean {
    val context = LocalContext.current
    val store = remember { KitchenStore(context) }
    var kitchenOn by remember { mutableStateOf(store.kitchenOn) }
    var threshold by remember { mutableStateOf(store.threshold) }
    var reminderOn by remember { mutableStateOf(store.reminderOn) }
    var reminderAt by remember { mutableStateOf(store.reminderAt) }
    var editingTime by remember { mutableStateOf(false) }
    SettingRow(
        label = "Küche",
        hint = "Aus: kein Küche-Tab, keine Teller, Schieber und Snack-Knöpfe, keine Erinnerungen, Recap oder Budget-Warnung. Alle Daten bleiben erhalten.",
        value = if (kitchenOn) "AN" else "AUS",
        valueColor = if (kitchenOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(kitchenOn, role = Role.Switch) { on ->
            kitchenOn = on
            store.kitchenOn = on
            KitchenReminder.sync(context)
        },
    )
    if (!kitchenOn) return false
    var currency by remember { mutableStateOf(Currency.symbol) }
    SortChips(Currency.options, currency, { it }, title = "Währung") {
        currency = it
        Currency.symbol = it
        store.currency = it
    }
    SettingRow(
        label = "Vorrat für mindestens",
        hint = "Weniger kochbereite Rezepte → die fehlenden Zutaten der nächstbesten Rezepte kommen auf die Einkaufsliste.",
        value = "$threshold REZEPTE",
        valueColor = Ink.Secondary,
    )
    Row {
        TextAction("− Weniger", Ink.Secondary) { threshold = (threshold - 1).coerceAtLeast(0); store.threshold = threshold }
        Spacer(Modifier.width(28.dp))
        TextAction("+ Mehr", Ink.Secondary) { threshold = (threshold + 1).coerceAtMost(9); store.threshold = threshold }
    }
    var nutritionOn by remember { mutableStateOf(store.nutritionOn) }
    var refs by remember { mutableStateOf(store.nutrientRefs) }
    var editingRefs by remember { mutableStateOf(false) }
    SettingRow(
        label = "Nährwerte",
        hint = "Netzdiagramm der Woche in der Küchen-Übersicht und im Recap. Grobe Richtwerte, keine Ernährungsberatung.",
        value = if (nutritionOn) "AN" else "AUS",
        valueColor = if (nutritionOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(nutritionOn, role = Role.Switch) { on -> nutritionOn = on; store.nutritionOn = on },
    )
    if (nutritionOn) {
        if (editingRefs) {
            val texts = remember { mutableStateOf(Nutrient.entries.associateWith { formatAmount(refs.getValue(it)) }) }
            Spacer(Modifier.height(12.dp))
            Nutrient.entries.forEach { n ->
                Field("${n.title} pro Tag (${n.unit})", texts.value.getValue(n), { v -> texts.value = texts.value + (n to v.filter { it.isDigit() || it == ',' || it == '.' }.take(7)) }, KeyboardType.Decimal, mono = true)
            }
            Row {
                TextAction("Übernehmen", BlockColors.Green) {
                    refs = Nutrient.entries.associateWith { n -> texts.value.getValue(n).replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: refs.getValue(n) }
                    store.nutrientRefs = refs
                    editingRefs = false
                }
                Spacer(Modifier.width(24.dp))
                TextAction("Standardwerte", Ink.Secondary) {
                    refs = Nutrient.entries.associateWith { it.dailyDefault }
                    store.nutrientRefs = refs
                    editingRefs = false
                }
            }
        } else {
            SettingRow(
                "Richtwerte pro Tag",
                "ÄNDERN",
                Ink.Secondary,
                Modifier.clickable { editingRefs = true },
                hint = Nutrient.entries.joinToString(" · ") { "${it.short} ${formatAmount(refs.getValue(it))} ${it.unit}" },
            )
        }
    }
    var lowAlert by remember { mutableStateOf(store.lowAlertOn) }
    SettingRow(
        label = "Hinweis bei knappen Standardsachen",
        hint = "Benachrichtigung, sobald eine Standardsache unter ihre Mindestmenge fällt. Auf der Einkaufsliste und im Tagesplan steht sie trotzdem.",
        value = if (lowAlert) "AN" else "AUS",
        valueColor = if (lowAlert) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(lowAlert, role = Role.Switch) { on -> lowAlert = on; store.lowAlertOn = on },
    )
    SettingRow(
        label = "Erinnerung",
        hint = "Ruhige Benachrichtigung mit der Einkaufsliste, nur wenn etwas draufsteht.",
        value = if (reminderOn) "AN" else "AUS",
        valueColor = if (reminderOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(reminderOn, role = Role.Switch) { on ->
            reminderOn = on
            store.reminderOn = on
            KitchenReminder.sync(context)
        },
    )
    if (editingTime) {
        var text by remember { mutableStateOf(formatClock(reminderAt)) }
        var error by remember { mutableStateOf(false) }
        Spacer(Modifier.height(12.dp))
        Field("Uhrzeit der Erinnerung", text, { text = it }, KeyboardType.Number, mono = true)
        if (error) Text("Uhrzeit als HH:MM eingeben.", style = Type.RowHint, color = BlockColors.Red)
        TextAction("Übernehmen", BlockColors.Green) {
            val t = parseClock(text)
            error = t == null
            if (t != null) {
                reminderAt = t
                store.reminderAt = t
                KitchenReminder.sync(context)
                editingTime = false
            }
        }
    } else {
        SettingRow("Uhrzeit der Erinnerung", formatClock(reminderAt), Ink.Primary, Modifier.clickable { editingTime = true })
    }
    return true
}

/** Füllstand einer Standardsache gegenüber der Mindestmenge. */
@Composable
private fun StockBar(share: Float, low: Boolean) {
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).height(3.dp).background(Ink.Track)) {
        Box(Modifier.fillMaxWidth(share).height(3.dp).background(if (low) BlockColors.Red else BlockColors.Green))
    }
}

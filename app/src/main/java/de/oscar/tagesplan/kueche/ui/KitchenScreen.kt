/*
 * Küche-Tab mit seinen drei Seiten.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.pager.HorizontalPager
import androidx.compose.foundation.pager.rememberPagerState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.global.daten.ViewStore
import de.oscar.tagesplan.global.logik.DishSort
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.daten.OnlineFacts
import de.oscar.tagesplan.kueche.daten.loadNutritionTable
import de.oscar.tagesplan.kueche.logik.Dish
import de.oscar.tagesplan.kueche.logik.Dishes.newDishId
import de.oscar.tagesplan.kueche.logik.Dishes.shoppingList
import de.oscar.tagesplan.kueche.logik.Facts
import de.oscar.tagesplan.kueche.logik.Food
import de.oscar.tagesplan.kueche.logik.HistoryRow
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.Ingredients.formatIngredient
import de.oscar.tagesplan.kueche.logik.Ingredients.parseIngredient
import de.oscar.tagesplan.kueche.logik.KitchenPage
import de.oscar.tagesplan.kueche.logik.KitchenSorting.sortDishes
import de.oscar.tagesplan.kueche.logik.KitchenSorting.sortPantry
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealLog.historyRows
import de.oscar.tagesplan.kueche.logik.NutritionLabel.factsKey
import de.oscar.tagesplan.kueche.logik.OverviewStats.fillKcal
import de.oscar.tagesplan.kueche.logik.OverviewStats.mealAverage
import de.oscar.tagesplan.kueche.logik.OverviewStats.priceAmount
import de.oscar.tagesplan.kueche.logik.OverviewStats.shortageText
import de.oscar.tagesplan.kueche.logik.OverviewStats.shortages
import de.oscar.tagesplan.kueche.logik.Pantry.addToPantry
import de.oscar.tagesplan.kueche.logik.Pantry.adjustAmount
import de.oscar.tagesplan.kueche.logik.Pantry.newlyLow
import de.oscar.tagesplan.kueche.logik.Pantry.replaceInPantry
import de.oscar.tagesplan.kueche.logik.Pantry.restockList
import de.oscar.tagesplan.kueche.logik.Pantry.setStock
import de.oscar.tagesplan.kueche.logik.Pantry.usedUp
import de.oscar.tagesplan.kueche.logik.ReceiptOcr.parseReceiptOcr
import de.oscar.tagesplan.kueche.logik.SnackBudget.snackKcal
import java.time.LocalDate
import kotlinx.coroutines.launch

/**
 * Küche (seit 1.40.0): drei Wisch-Seiten. Übersicht (Mangel-Hinweis, Kalorien heute, Netzdiagramm der Woche, Ø je
 * Mahlzeit, Recap), Rezepte (Zutaten, Kalorien, Preis) und Vorrat mit der Einkaufsliste als Vollbild. Gekocht wird
 * über die Essens-Auswahl (Heute und Sperrbildschirm).
 *
 * @param today heutiges Datum
 * @param active true, solange der Bildschirm sichtbar ist
 * @param motion true, wenn Bewegung erlaubt ist
 * @param onChange wird mit dem neuen Wert aufgerufen
 */
@Composable
fun KitchenScreen(today: LocalDate, active: Boolean, motion: Boolean, onChange: () -> Unit) {
    val context = LocalContext.current
    val store = remember { KitchenStore(context) }
    val view = remember { ViewStore(context) }
    val mealStore = remember { MealStore(context) }
    val table = remember { loadNutritionTable(context) }
    // Vorrat
    var pantry by remember { mutableStateOf(store.pantry) }
    // Rezepte
    var dishes by remember { mutableStateOf(store.dishes) }
    // Gekochtes für die Nährwerte
    var meals by remember { mutableStateOf(store.cookedMeals) }
    // Eigene Nährwerte je Zutat
    var facts by remember { mutableStateOf(store.facts) }
    // Eingetragene Mahlzeiten
    var records by remember { mutableStateOf(fillKcal(mealStore.records, table, facts)) }
    // Zutatenpreise
    var prices by remember { mutableStateOf(mealStore.prices) }
    // Eingetragene Snacks
    var snacks by remember { mutableStateOf(mealStore.snacks) }
    // Von Hand ergänzte Einkaufsposten
    var extra by remember { mutableStateOf(store.extraShopping) }
    // Sortierung der Rezepte
    var dishSort by remember { mutableStateOf(view.dishSort) }
    // Rezept im Editor; null = keiner
    var edited by remember { mutableStateOf<Dish?>(null) }
    // Aufgeklappte Rezepte
    var openDishes by rememberSaveable { mutableStateOf(setOf<String>()) }
    // Zutat mit offenem Editor
    var openPantry by rememberSaveable { mutableStateOf<String?>(null) }
    // Gerade gekaufte Zutat, für die nach dem Preis gefragt wird
    var priced by remember { mutableStateOf<Ingredient?>(null) }
    // Vollbild Einkaufsliste
    var showShopping by rememberSaveable { mutableStateOf(false) }
    // Vollbild Wochen-Recap
    var showRecap by rememberSaveable { mutableStateOf(false) }
    // Vollbild Mahlzeiten-Verlauf
    var showHistory by rememberSaveable { mutableStateOf(false) }
    val receipt = remember { ReceiptState() }
    val nutritionOn = remember { store.nutritionOn }
    val refs = remember { store.nutrientRefs }
    // Zählt hoch, wenn der Verlauf neu gelesen werden muss
    var histVersion by remember { mutableStateOf(0) }
    // Angetippter Eintrag von heute
    var editingRow by remember { mutableStateOf<HistoryRow?>(null) }
    // Eingabe Kassenbon offen
    var showBon by rememberSaveable { mutableStateOf(false) }
    // Eingabe neue Zutat offen
    var addingItem by rememberSaveable { mutableStateOf(false) }
    // true = Online-Schätzung läuft
    var onlineBusy by remember { mutableStateOf(false) }
    // Ergebnis oder Fehler der Online-Schätzung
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
                            Text(onlineMsg ?: "Sendet nur die Namen auswärts gegessener Gerichte an Open Food Facts.", style = Type.RowHint, color = Ink.Tertiary)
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

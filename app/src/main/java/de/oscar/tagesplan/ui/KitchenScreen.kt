package de.oscar.tagesplan.ui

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
import androidx.compose.foundation.lazy.LazyListScope
import de.oscar.tagesplan.data.ViewStore
import de.oscar.tagesplan.logic.DishSort
import de.oscar.tagesplan.logic.sortDishes
import de.oscar.tagesplan.logic.sortPantry
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.logic.DinnerChoice
import de.oscar.tagesplan.logic.Dish
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.addToPantry
import de.oscar.tagesplan.logic.dinnerOn
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.formatIngredient
import de.oscar.tagesplan.logic.isReady
import de.oscar.tagesplan.logic.missingFor
import de.oscar.tagesplan.logic.newDishId
import de.oscar.tagesplan.logic.parseClock
import de.oscar.tagesplan.logic.parseIngredient
import de.oscar.tagesplan.logic.shoppingList
import de.oscar.tagesplan.logic.usedUp
import de.oscar.tagesplan.logic.Stock
import de.oscar.tagesplan.logic.adjustAmount
import de.oscar.tagesplan.logic.cook
import de.oscar.tagesplan.logic.formatAmount
import de.oscar.tagesplan.logic.isLow
import de.oscar.tagesplan.logic.newlyLow
import de.oscar.tagesplan.logic.replaceInPantry
import de.oscar.tagesplan.logic.restockList
import de.oscar.tagesplan.logic.setStock
import de.oscar.tagesplan.logic.ingredientFrom
import de.oscar.tagesplan.R
import de.oscar.tagesplan.logic.CookedMeal
import de.oscar.tagesplan.logic.Food
import de.oscar.tagesplan.logic.NUTRIENT_LOW_SHARE
import de.oscar.tagesplan.logic.NUTRITION_DAYS
import de.oscar.tagesplan.logic.Nutrient
import de.oscar.tagesplan.logic.lowNutrients
import de.oscar.tagesplan.logic.mealShares
import de.oscar.tagesplan.logic.nutrientsOf
import de.oscar.tagesplan.logic.parseNutritionTable
import de.oscar.tagesplan.logic.recentMeals
import de.oscar.tagesplan.logic.suggestFoods
import de.oscar.tagesplan.logic.weekShares
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.sp
import kotlin.math.roundToInt
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate

/**
 * Küche (eigener Tab seit 1.15.0, seit 1.32.0 ausgebaut): tägliche To-do-Liste mit den Mahlzeiten ([todos]), Gericht für
 * heute Abend, Einkaufsliste (abhaken = in den Vorrat), Rezepte mit Richtwert-Mengen und „Gekocht“ (zieht die angepassten
 * Mengen vom Vorrat ab), Vorrat (A–Z) mit Stand von Hand (viel/wenig/leer) und Standardsachen mit Mindestmenge.
 * Fällt eine Standardsache darunter, steht sie auf der Einkaufsliste, im Tagesplan am Koch-Block und kommt eine
 * Benachrichtigung ([KitchenReminder.notifyLow]). Schwelle und Erinnerungen stehen in Optionen → Küche.
 * [onChange] nach jeder Änderung, damit Heute und Kalender den Koch-Hinweis neu zeigen.
 */
@Composable
fun KitchenScreen(today: LocalDate, onChange: () -> Unit, todos: LazyListScope.() -> Unit) {
    val context = LocalContext.current
    val store = remember { KitchenStore(context) }
    val view = remember { ViewStore(context) }
    var pantry by remember { mutableStateOf(store.pantry) }
    var dishes by remember { mutableStateOf(store.dishes) }
    var dishSort by remember { mutableStateOf(view.dishSort) }
    var choice by remember { mutableStateOf(store.dinner) }
    var editingDishes by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf<Dish?>(null) }
    var cooking by remember { mutableStateOf<Dish?>(null) }
    var lastCooked by remember { mutableStateOf(store.lastCooked) }
    var openPantry by remember { mutableStateOf<String?>(null) }
    var extra by remember { mutableStateOf(store.extraShopping) }
    val mealStore = remember { MealStore(context) }
    var priced by remember { mutableStateOf<Ingredient?>(null) }
    var meals by remember { mutableStateOf(store.cookedMeals) }
    val nutritionOn = remember { store.nutritionOn }
    val refs = remember { store.nutrientRefs }
    val table = remember(nutritionOn) {
        if (nutritionOn) parseNutritionTable(context.resources.openRawResource(R.raw.naehrwerte).bufferedReader().use { it.readText() }) else emptyList()
    }

    val dinner = dinnerOn(choice, dishes, today)
    val shopping = shoppingList(dishes, pantry, store.threshold, dinner, extra)
    val restock = restockList(pantry).map { it.name.lowercase() }.toSet()
    val setPantry = { p: List<Ingredient> ->
        KitchenReminder.notifyLow(context, newlyLow(pantry, p))
        pantry = p
        store.pantry = p
        onChange()
    }
    val setDishes = { d: List<Dish> -> dishes = d; store.dishes = d; onChange() }

    val pager = rememberPagerState(initialPage = view.kitchenPage.coerceIn(0, KitchenPage.entries.lastIndex)) { KitchenPage.entries.size }
    LaunchedEffect(pager.currentPage) { view.kitchenPage = pager.currentPage }
    val scope = rememberCoroutineScope()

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
            LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 0.dp, bottom = 32.dp)) {
                when (KitchenPage.entries[page]) {
                    KitchenPage.Overview -> {
                    todos()
                    item {
                        Spacer(Modifier.height(40.dp))
                        Label("Heute Abend")
                        Spacer(Modifier.height(8.dp))
                        Text(dinner?.name ?: "Noch nichts gewählt", style = Type.NextTitle, color = if (dinner != null) Ink.Primary else Ink.Tertiary)
                        Spacer(Modifier.height(4.dp))
                        Text(
                            when {
                                dinner == null -> if (dishes.isEmpty()) "Unter Rezepte eigene Rezepte anlegen." else "Unter Rezepte ein Rezept antippen. Die Kochzeit erscheint dann im Koch-Block."
                                isReady(dinner, pantry) -> "${dinner.cookMinutes} Min Kochzeit · kochbereit"
                                else -> "${dinner.cookMinutes} Min Kochzeit · fehlt: ${missingFor(dinner, pantry).joinToString(", ") { it.name }}"
                            },
                            style = Type.RowHint,
                            color = Ink.Tertiary,
                        )
                        Header("Einkaufsliste", "${shopping.size}")
                        if (shopping.isEmpty()) Text("Nichts nötig.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 14.dp))
                    }
                    items(shopping, key = { "shop:" + it.name }) { item ->
                        // Abhaken = gekauft: wandert sofort in den Vorrat (und fällt dadurch von der Liste).
                        CheckRow(
                            formatIngredient(item),
                            hint = if (item.name.lowercase() in restock) "Standardsache, unter der Mindestmenge" else null,
                            onCheck = {
                                setPantry(addToPantry(pantry, listOf(item)))
                                priced = item
                                extra = extra.filter { it.name.lowercase() != item.name.lowercase() }
                                store.extraShopping = extra
                            },
                        )
                    }
                        item {
                            priced?.let { p -> PriceAsk(p, onSave = { mealStore.setPrice(p, it); priced = null }, onSkip = { priced = null }) }
                            Text("Kassenbon eintragen und Essenskosten: Optionen → Küche.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(top = 14.dp))
                        }
                    if (nutritionOn) item {
                        val recent = recentMeals(meals, today)
                        val shares = remember(meals, today) { weekShares(meals, today, table, refs) }
                        val preferred = pantry.map { it.name } + dishes.flatMap { d -> d.ingredients.map { it.name } }
                        val suggestions = lowNutrients(shares).map { it to suggestFoods(it, table, preferred) }.takeIf { recent.isNotEmpty() }.orEmpty()
                        Header("Nährwerte", "letzte $NUTRITION_DAYS Tage")
                        NutritionWeek(recent, shares, suggestions, shopping.map { it.name.lowercase() }.toSet()) { f ->
                            extra = extra + Ingredient(f.name)
                            store.extraShopping = extra
                            onChange()
                        }
                    }
                    }
                    KitchenPage.Recipes -> {
                    item {
                        Header("Rezepte", "${dishes.count { isReady(it, pantry) }}/${dishes.size} kochbereit")
                        Row {
                            lastCooked?.let { (name, day) ->
                                Text("Zuletzt gekocht: $name" + if (day == today) " (heute)" else "", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.weight(1f).padding(top = 14.dp))
                            } ?: Spacer(Modifier.weight(1f))
                            TextAction(if (editingDishes) "FERTIG" else "BEARBEITEN", Ink.Secondary) { editingDishes = !editingDishes; edited = null; cooking = null }
                        }
                        if (dishes.isEmpty() && !editingDishes) Text("Noch keine Rezepte. „Bearbeiten“ → „+ Rezept hinzufügen“.", style = Type.RowHint, color = Ink.Tertiary)
                        if (!editingDishes && dishes.isNotEmpty()) SortChips(DishSort.entries, dishSort, { it.label }) { dishSort = it; view.dishSort = it }
                    }
                    items(if (editingDishes) dishes else sortDishes(dishes, dishSort, pantry), key = { "dish:" + it.id }) { dish ->
                        val missing = missingFor(dish, pantry)
                        when {
                            edited?.id == dish.id -> DishEditor(
                                dish,
                                onSave = { d -> setDishes(dishes.map { if (it.id == d.id) d else it }); edited = null },
                                onDelete = { setDishes(dishes.filter { it.id != dish.id }); edited = null },
                                onCancel = { edited = null },
                            )
                            editingDishes -> CheckRow(dish.name, "${dish.cookMinutes} Min · ›", checked = null, onCheck = { edited = dish })
                            cooking?.id == dish.id -> CookPanel(
                                dish,
                                onCooked = { used ->
                                    setPantry(cook(pantry, used))
                                    lastCooked = dish.name to today
                                    store.lastCooked = lastCooked
                                    store.addCooked(CookedMeal(today, dish.name, used))
                                    meals = store.cookedMeals
                                    cooking = null
                                },
                                onCancel = { cooking = null },
                            )
                            else -> CheckRow(
                                dish.name,
                                hint = "${dish.cookMinutes} Min · " + if (missing.isEmpty()) "kochbereit" else "fehlt: ${missing.joinToString(", ", transform = ::formatIngredient)}",
                                hintColor = if (missing.isEmpty()) BlockColors.Green else Ink.Tertiary,
                                checked = dish.id == dinner?.id,
                                action = "GEKOCHT" to { cooking = dish },
                                below = if (nutritionOn) ({ NutrientStrip(remember(dish, refs) { mealShares(nutrientsOf(dish.ingredients, table), refs) }) }) else null,
                                onCheck = {
                                    choice = if (dish.id == dinner?.id) null else DinnerChoice(dish.id, today)
                                    store.dinner = choice
                                    onChange()
                                },
                            )
                        }
                    }
                    if (editingDishes) item {
                        val draft = edited
                        if (draft != null && dishes.none { it.id == draft.id }) {
                            DishEditor(draft, onSave = { setDishes(dishes + it); edited = null }, onDelete = {}, onCancel = { edited = null })
                        } else {
                            TextAction("+ Rezept hinzufügen", BlockColors.Green) { edited = Dish(newDishId(dishes), "", emptyList(), 20) }
                        }
                    }
                    }
                    KitchenPage.Pantry -> {
                    item {
                        Header("Vorrat", "${pantry.size}")
                        var text by remember { mutableStateOf("") }
                        Spacer(Modifier.height(14.dp))
                        Field("Hinzufügen, z. B. „500 g Nudeln“ oder „Milch“", text, { text = it })
                        TextAction("Hinzufügen", BlockColors.Green) {
                            parseIngredient(text)?.let { setPantry(addToPantry(pantry, listOf(it))); text = "" }
                        }
                        Text(
                            if (pantry.isEmpty()) "Noch leer. Danach wächst der Vorrat mit jedem abgehakten Einkauf."
                            else "Antippen: Menge, Stand (viel, wenig, leer) und Standardsache mit Mindestmenge.",
                            style = Type.RowHint, color = Ink.Tertiary,
                        )
                    }
                    items(sortPantry(pantry), key = { "pantry:" + it.name }) { item ->
                        if (openPantry == item.name) {
                            PantryEditor(
                                item,
                                onSave = { setPantry(replaceInPantry(pantry, item.name, it)); openPantry = null },
                                onStock = { setPantry(setStock(pantry, item.name, it)) },
                                onRemove = { setPantry(usedUp(pantry, item.name)); openPantry = null },
                                onClose = { openPantry = null },
                            )
                        } else {
                            val low = isLow(item)
                            CheckRow(
                                formatIngredient(item),
                                hint = listOfNotNull(
                                    item.stock?.let { "Stand: ${it.label}" },
                                    if (item.staple) "Standard" + (item.minimum?.let { " ab ${formatAmount(it)} ${item.unit}".trimEnd() } ?: "") else null,
                                    if (low) "knapp" else null,
                                ).joinToString(" · ").ifEmpty { null },
                                hintColor = if (low) BlockColors.Red else Ink.Tertiary,
                                checked = null,
                                mark = low,
                                below = stapleShare(item)?.let { share -> ({ StockBar(share, low) }) },
                                onCheck = { openPantry = item.name },
                            )
                        }
                    }
                    }
                }
            }
        }
    }
}

/**
 * Gekocht eintragen: die Richtwert-Mengen des Rezepts als Vorschlag, mit Plus/Minus schnell anpassbar (muss nicht).
 * Zutaten ohne Menge werden nicht abgezogen. Der Vorrat wird nie negativ ([cook]).
 */
@Composable
private fun CookPanel(dish: Dish, onCooked: (List<Ingredient>) -> Unit, onCancel: () -> Unit) {
    var amounts by remember(dish.id) { mutableStateOf(dish.ingredients.map { it.amount }) }
    Column(
        Modifier
            .padding(vertical = 12.dp)
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp))
            .padding(18.dp),
    ) {
        Label("Gekocht: ${dish.name}")
        Text("Vorschlag aus dem Rezept, nach Gefühl anpassen. Wird vom Vorrat abgezogen.", style = Type.RowHint, color = Ink.Tertiary)
        Spacer(Modifier.height(8.dp))
        dish.ingredients.forEachIndexed { i, ing ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ing.name, style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                val a = amounts[i]
                if (a == null) {
                    Text("nach Gefühl", style = Type.RowHint, color = Ink.Tertiary)
                } else {
                    fun set(steps: Int) { amounts = amounts.toMutableList().also { it[i] = adjustAmount(a, ing.unit, steps) } }
                    TextAction("−", Ink.Secondary) { set(-1) }
                    Text("${formatAmount(a)} ${ing.unit}".trimEnd(), style = Type.Clock, color = if (a == ing.amount) Ink.Secondary else Ink.Primary, modifier = Modifier.padding(horizontal = 12.dp))
                    TextAction("+", Ink.Secondary) { set(1) }
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Eintragen", BlockColors.Green) {
                onCooked(dish.ingredients.mapIndexed { i, ing -> ing.copy(amount = amounts[i]) })
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary, onCancel)
        }
    }
}

/** Zutat im Vorrat bearbeiten: Menge und Einheit, Stand von Hand, Standardsache mit Mindestmenge, entfernen. */
@Composable
private fun PantryEditor(item: Ingredient, onSave: (Ingredient) -> Unit, onStock: (Stock?) -> Unit, onRemove: () -> Unit, onClose: () -> Unit) {
    var amount by remember(item) { mutableStateOf(item.amount?.let(::formatAmount).orEmpty()) }
    var unit by remember(item) { mutableStateOf(item.unit) }
    var staple by remember(item) { mutableStateOf(item.staple) }
    var minimum by remember(item) { mutableStateOf(item.minimum?.let(::formatAmount).orEmpty()) }
    var error by remember(item) { mutableStateOf<String?>(null) }
    Column(
        Modifier
            .padding(vertical = 12.dp)
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp))
            .padding(18.dp),
    ) {
        Text(item.name, style = Type.RowTitle, color = Ink.Primary)
        SortChips(listOf(null) + Stock.entries, item.stock, { it?.label ?: "Zahl" }, title = "Stand", onSelect = onStock)
        Field("Menge (leer = ohne Zahl)", amount, { amount = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(8) }, KeyboardType.Decimal, mono = true)
        Row {
            val step = { steps: Int -> amount = formatAmount(adjustAmount(amount.replace(',', '.').toDoubleOrNull() ?: 0.0, unit, steps)) }
            TextAction("− Weniger", Ink.Secondary) { step(-1) }
            Spacer(Modifier.width(28.dp))
            TextAction("+ Mehr", Ink.Secondary) { step(1) }
        }
        Field("Einheit, z. B. g, ml, Stk", unit, { unit = it.take(8) })
        SettingRow(
            label = "Standardsache",
            hint = "Soll immer da sein. Unter der Mindestmenge: Einkaufsliste, Tagesplan und Benachrichtigung.",
            value = if (staple) "AN" else "AUS",
            valueColor = if (staple) BlockColors.Green else Ink.Tertiary,
            modifier = Modifier.toggleable(staple, role = Role.Switch) { staple = it },
        )
        if (staple) Field("Mindestmenge (gleiche Einheit)", minimum, { minimum = it.filter { c -> c.isDigit() || c == ',' || c == '.' }.take(8) }, KeyboardType.Decimal, mono = true)
        error?.let { Text(it, style = Type.RowHint, color = BlockColors.Red) }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val a = amount.replace(',', '.').takeIf { it.isNotBlank() }?.toDoubleOrNull()
                val m = minimum.replace(',', '.').takeIf { it.isNotBlank() }?.toDoubleOrNull()
                error = when {
                    amount.isNotBlank() && (a == null || a < 0) -> "Menge als Zahl eingeben."
                    staple && minimum.isNotBlank() && (m == null || m < 0) -> "Mindestmenge als Zahl eingeben."
                    else -> null
                }
                if (error == null) {
                    // Neue Zahl eingegeben: der von Hand gesetzte Stand gilt dann nicht mehr.
                    val stock = if (a != item.amount) null else item.stock
                    onSave(item.copy(amount = a, unit = unit.trim(), stock = stock, staple = staple, minimum = if (staple) m else null))
                }
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Schließen", Ink.Secondary, onClose)
            Spacer(Modifier.weight(1f))
            TextAction("Entfernen", BlockColors.Red, onRemove)
        }
    }
}

@Composable
private fun Header(title: String, right: String, modifier: Modifier = Modifier) {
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
private fun DishEditor(initial: Dish, onSave: (Dish) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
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
internal fun KitchenSettings() {
    val context = LocalContext.current
    val store = remember { KitchenStore(context) }
    var threshold by remember { mutableStateOf(store.threshold) }
    var reminderOn by remember { mutableStateOf(store.reminderOn) }
    var reminderAt by remember { mutableStateOf(store.reminderAt) }
    var editingTime by remember { mutableStateOf(false) }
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
        hint = "Balken je Rezept, Wochenübersicht und Vorschläge im Koch-Tab. Grobe Richtwerte, keine Ernährungsberatung.",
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
}

/** Nährstoffe eines Rezepts als kleine Balken (Anteil am Richtwert einer Mahlzeit, voll ab 100 %). */
@Composable
private fun NutrientStrip(shares: Map<Nutrient, Double>) {
    Row(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalArrangement = Arrangement.spacedBy(6.dp)) {
        Nutrient.entries.forEach { n ->
            val share = shares[n] ?: 0.0
            Column(Modifier.weight(1f).semantics(mergeDescendants = true) { contentDescription = "${n.title} etwa ${(share * 100).roundToInt()} Prozent einer Mahlzeit" }, horizontalAlignment = Alignment.CenterHorizontally) {
                Box(Modifier.fillMaxWidth().height(18.dp).background(Ink.Track), contentAlignment = Alignment.BottomCenter) {
                    Box(Modifier.fillMaxWidth().fillMaxHeight(share.coerceIn(0.0, 1.0).toFloat()).background(if (share >= NUTRIENT_LOW_SHARE) BlockColors.Green else Ink.Secondary))
                }
                Text(n.short, style = Type.RowHint.copy(fontSize = 9.sp), color = Ink.Tertiary, maxLines = 1)
            }
        }
    }
}

/**
 * Wochenübersicht: Anteil am Richtwert je Nährstoff aus den gekochten Mahlzeiten der letzten [NUTRITION_DAYS] Tage,
 * knappe rot; für die knappsten Vorschläge aus der Tabelle (Vorrat und Rezepte zuerst), Tipp legt sie auf die Einkaufsliste.
 */
@Composable
private fun NutritionWeek(meals: List<CookedMeal>, shares: Map<Nutrient, Double>, suggestions: List<Pair<Nutrient, List<Food>>>, onList: Set<String>, onAdd: (Food) -> Unit) {
    Text("Grobe Richtwerte aus einer eigenen Tabelle, keine Ernährungsberatung. Zählt nur, was als gekocht eingetragen ist; Zutaten ohne Tabelleneintrag oder Menge fehlen.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp))
    if (meals.isEmpty()) {
        Text("In den letzten $NUTRITION_DAYS Tagen nichts als gekocht eingetragen. „GEKOCHT“ am Rezept.", style = Type.RowHint, color = Ink.Tertiary)
        return
    }
    Text("${meals.size} ${if (meals.size == 1) "Mahlzeit" else "Mahlzeiten"} · Richtwert: ein Drittel des Tagesbedarfs je Tag", style = Type.RowHint, color = Ink.Secondary)
    Spacer(Modifier.height(6.dp))
    Nutrient.entries.forEach { n ->
        val share = shares[n] ?: 0.0
        val low = share < NUTRIENT_LOW_SHARE
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(n.title, style = Type.RowHint, color = if (low) BlockColors.Red else Ink.Secondary, modifier = Modifier.weight(1f))
            Box(Modifier.width(96.dp).height(4.dp).background(Ink.Track)) {
                Box(Modifier.fillMaxWidth(share.coerceIn(0.0, 1.0).toFloat()).height(4.dp).background(if (low) BlockColors.Red else BlockColors.Green))
            }
            Text("${(share * 100).roundToInt()} %", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(64.dp).padding(start = 12.dp))
        }
    }
    suggestions.forEach { (n, foods) ->
        Spacer(Modifier.height(10.dp))
        Text("Wenig ${n.title}, zum Beispiel:", style = Type.RowHint, color = Ink.Secondary)
        Row(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
            foods.forEach { f ->
                if (f.name.lowercase() in onList) Text("${f.name} ✓", style = Type.RowHint, color = BlockColors.Green, modifier = Modifier.padding(vertical = 12.dp))
                else TextAction("+ ${f.name}", BlockColors.Green) { onAdd(f) }
            }
        }
    }
}

/** Füllstand einer Standardsache gegenüber der Mindestmenge. */
@Composable
private fun StockBar(share: Float, low: Boolean) {
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).height(3.dp).background(Ink.Track)) {
        Box(Modifier.fillMaxWidth(share).height(3.dp).background(if (low) BlockColors.Red else BlockColors.Green))
    }
}

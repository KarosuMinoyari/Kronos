package de.oscar.tagesplan.ui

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
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate

/**
 * Küche (eigener Tab seit 1.15.0): tägliche To-do-Liste mit den Mahlzeiten ([todos]), Gericht für heute Abend,
 * Einkaufsliste, Gerichte (sortierbar), Vorrat (A–Z). Schwelle und Erinnerung stehen in Optionen → Küche.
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

    val dinner = dinnerOn(choice, dishes, today)
    val shopping = shoppingList(dishes, pantry, store.threshold, dinner)
    val setPantry = { p: List<Ingredient> -> pantry = p; store.pantry = p; onChange() }
    val setDishes = { d: List<Dish> -> dishes = d; store.dishes = d; onChange() }

    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 0.dp, bottom = 32.dp)) {
        todos()
        item {
            Spacer(Modifier.height(40.dp))
            Label("Heute Abend")
            Spacer(Modifier.height(8.dp))
            Text(dinner?.name ?: "Noch nichts gewählt", style = Type.NextTitle, color = if (dinner != null) Ink.Primary else Ink.Tertiary)
            Spacer(Modifier.height(4.dp))
            Text(
                when {
                    dinner == null -> "Unten ein Gericht antippen. Die Kochzeit erscheint dann im Koch-Block."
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
            CheckRow(formatIngredient(item), hint = null, onCheck = { setPantry(addToPantry(pantry, listOf(item))) })
        }
        item {
            Header("Gerichte", "${dishes.count { isReady(it, pantry) }}/${dishes.size} kochbereit")
            Row {
                Spacer(Modifier.weight(1f))
                TextAction(if (editingDishes) "FERTIG" else "BEARBEITEN", Ink.Secondary) { editingDishes = !editingDishes; edited = null }
            }
            if (!editingDishes) SortChips(DishSort.entries, dishSort, { it.label }) { dishSort = it; view.dishSort = it }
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
                else -> CheckRow(
                    dish.name,
                    hint = "${dish.cookMinutes} Min · " + if (missing.isEmpty()) "kochbereit" else "fehlt: ${missing.joinToString(", ", transform = ::formatIngredient)}",
                    hintColor = if (missing.isEmpty()) BlockColors.Green else Ink.Tertiary,
                    checked = dish.id == dinner?.id,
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
                TextAction("+ Gericht hinzufügen", BlockColors.Green) { edited = Dish(newDishId(dishes), "", emptyList(), 20) }
            }
        }
        item {
            Header("Vorrat", "${pantry.size}")
            var text by remember { mutableStateOf("") }
            Spacer(Modifier.height(14.dp))
            Field("Hinzufügen, z. B. „500 g Nudeln“ oder „Milch“", text, { text = it })
            TextAction("Hinzufügen", BlockColors.Green) {
                parseIngredient(text)?.let { setPantry(addToPantry(pantry, listOf(it))); text = "" }
            }
            if (pantry.isEmpty()) Text("Noch leer.", style = Type.RowHint, color = Ink.Tertiary)
        }
        items(sortPantry(pantry), key = { "pantry:" + it.name }) { item ->
            Column {
                Row(Modifier.fillMaxWidth().heightIn(min = 56.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(formatIngredient(item), style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                    TextAction("Aufgebraucht", Ink.Secondary) { setPantry(usedUp(pantry, item.name)) }
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
            }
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
private fun CheckRow(title: String, hint: String?, checked: Boolean? = false, hintColor: androidx.compose.ui.graphics.Color = Ink.Tertiary, onCheck: () -> Unit) {
    Column(Modifier.clickable(role = Role.Button, onClick = onCheck)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (checked != null) {
                val box = Modifier.size(18.dp)
                val shape = RoundedCornerShape(3.dp)
                Box(if (checked) box.background(BlockColors.Coral, shape) else box.border(1.5.dp, Ink.Tertiary, shape))
                Spacer(Modifier.width(18.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.RowTitle, color = Ink.Primary)
                hint?.let { Text(it, style = Type.RowHint, color = hintColor) }
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/** Gericht bearbeiten: Name, Kochzeit, Zutaten (eine pro Zeile, z. B. „250 g Nudeln“). */
@Composable
private fun DishEditor(initial: Dish, onSave: (Dish) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var minutes by remember { mutableStateOf(initial.cookMinutes.toString()) }
    var ingredients by remember { mutableStateOf(initial.ingredients.joinToString("\n", transform = ::formatIngredient)) }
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
        Label("Zutaten, eine pro Zeile")
        Spacer(Modifier.height(6.dp))
        BasicTextField(
            value = ingredients,
            onValueChange = { ingredients = it },
            textStyle = Type.RowTitle.copy(color = Ink.Primary),
            cursorBrush = SolidColor(Ink.Primary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 4.dp),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Track))
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = Type.RowHint, color = BlockColors.Red)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val list = ingredients.lines().mapNotNull(::parseIngredient)
                val m = minutes.toIntOrNull()
                error = when {
                    name.isBlank() -> "Bitte einen Namen eingeben."
                    m == null || m == 0 -> "Kochzeit in Minuten eingeben."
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
        hint = "Weniger kochbereite Gerichte → die fehlenden Zutaten der nächstbesten Gerichte kommen auf die Einkaufsliste.",
        value = "$threshold GERICHTE",
        valueColor = Ink.Secondary,
    )
    Row {
        TextAction("− Weniger", Ink.Secondary) { threshold = (threshold - 1).coerceAtLeast(0); store.threshold = threshold }
        Spacer(Modifier.width(28.dp))
        TextAction("+ Mehr", Ink.Secondary) { threshold = (threshold + 1).coerceAtMost(9); store.threshold = threshold }
    }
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

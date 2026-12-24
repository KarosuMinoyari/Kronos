/*
 * Vollbild zum Eintragen einer Mahlzeit.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.logik.Dish
import de.oscar.tagesplan.kueche.logik.Dishes.newDishId
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.Ingredients.formatAmount
import de.oscar.tagesplan.kueche.logik.Ingredients.notDeductible
import de.oscar.tagesplan.kueche.logik.InputKind
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealCosts.mealCost
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.Nutrient
import de.oscar.tagesplan.kueche.logik.Pantry.adjustAmount

/**
 * Vollbild-Eingabe (Essen oder Snack): Zifferntasten ohne System-Tastatur, Kamera-Knopf neben dem Preis. Der Stand liegt
 * im [MealUi] und überlebt Entsperren, Galerie und Kamera.
 *
 * @param ui Zustand der Eingabe
 */
@Composable
fun MealSheet(ui: MealUi) {
    val context = LocalContext.current
    if (ui.photo) {
        // Frühstücksfoto: Aufnahme nur im Speicher, danach ist das Frühstück abgehakt und der Morgenwecker still.
        Box(Modifier.fillMaxSize().background(Ink.Background).pointerInput(Unit) { detectTapGestures { } }) {
            CameraCapture(
                onShot = { shot ->
                    shot.recycle()
                    MealStore(context).recordPhoto(Meal.Breakfast)
                    ui.closePhoto()
                    ui.changed()
                },
                onCancel = ui::closePhoto,
            )
        }
        return
    }
    val input = ui.input
    if (!input.active) return
    val scanner = rememberScanner(inApp = true) { r -> ui.update { applyScan(it, r) } }
    BackHandler(onBack = ui::close)
    Box(
        Modifier.fillMaxSize().background(Ink.Background)
            .pointerInput(Unit) { detectTapGestures { } }, // nichts darunter antippen
    ) {
        Column(Modifier.fillMaxSize().safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 20.dp)) {
            if (input.kind == InputKind.Snack) SnackBody(ui, scanner, MealStore(context)) else MealBody(ui, scanner, MealStore(context), KitchenStore(context))
        }
        ScanOverlay(scanner)
    }
}

/**
 * Weist auf Zutaten hin, die nicht abgebucht werden können.
 *
 * @param pantry Vorrat
 * @param amounts Mengen der Zutaten
 */
@Composable
internal fun NotDeducted(pantry: List<Ingredient>, amounts: List<Ingredient>) {
    val names = notDeductible(pantry, amounts)
    if (names.isNotEmpty()) {
        Text("Wird nicht vom Vorrat abgezogen: ${names.joinToString(", ")}", style = Type.RowHint, color = BlockColors.Orange, modifier = Modifier.padding(top = 8.dp))
    }
}

/**
 * Eingabe einer Mahlzeit: auswärts oder selbst gekocht.
 *
 * @param ui Zustand der Eingabe
 * @param scanner Foto- und Texterkennung
 * @param store zugehöriger Speicher
 * @param kitchen Speicher der Küche
 */
@Composable
private fun MealBody(ui: MealUi, scanner: Scanner, store: MealStore, kitchen: KitchenStore) {
    val input = ui.input
    val meal = input.meal ?: return
    // Rezepte zur Auswahl
    var dishes by remember(meal) { mutableStateOf(kitchen.dishes) }
    // true = „Neues Rezept“ offen
    var creating by remember(meal) { mutableStateOf(false) }
    val dish = dishes.firstOrNull { it.id == input.dishId }
    val selectDish = { d: Dish? -> ui.update { it.copy(dishId = d?.id, amounts = d?.ingredients.orEmpty()) } }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(meal.title, style = Type.NextTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
        TextAction("Abbrechen", Ink.Secondary, ui::close)
    }
    Label(if (input.away) "Auswärts essen" else "Selber kochen", color = BlockColors.Yellow)
    Spacer(Modifier.height(18.dp))
    if (input.away) {
        // Nährwerte vom Foto, aus der Suche oder von Hand (Felder erscheinen dann darunter).
        NutritionSearch(
            input.typed["Name"].orEmpty(),
            onName = { v -> ui.update { it.copy(typed = it.typed + ("Name" to v)) } },
            onSearched = { ui.update { it.copy(typed = it.typed + ("Searched" to "1")) } },
        ) { f, grams ->
            val values = mapOf(
                AwayField.Kcal to f.kcal?.let { Math.round(it).toDouble() }, AwayField.Protein to f.nutrients[Nutrient.Protein],
                AwayField.Fat to f.fat, AwayField.Carbs to f.carbs, AwayField.Fiber to f.nutrients[Nutrient.Fiber],
            )
            ui.update { input ->
                input.copy(
                    typed = input.typed - values.keys.map { it.name }.toSet() +
                        values.entries.mapNotNull { (k, v) -> v?.let { k.name to formatAmount(it) } } +
                        (AwayField.Grams.name to Math.round(grams).toString()),
                    read = input.read - values.keys.map { it.name }.toSet(),
                    extras = f.nutrients - Nutrient.Protein - Nutrient.Fiber,
                )
            }
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            FieldBox(ui, AwayField.Price, Modifier.weight(1f))
            FieldBox(ui, AwayField.Grams, Modifier.weight(1f))
        }
        Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            PhotoBox(if (scanner.busy) "Liest …" else "Foto: Nährwerte", !scanner.busy, Modifier.weight(1f).heightIn(min = 56.dp)) { scanner.camera() }
            PhotoBox("Galerie", !scanner.busy, Modifier.weight(1f).heightIn(min = 56.dp)) { scanner.gallery() }
        }
        scanner.message?.let { Text(it, style = Type.RowHint, color = BlockColors.Red) }
        val got = awayFacts(input.typed, input.extras)
        Text(
            if (got == null) "Ohne Foto oder Suche werden nur Name, Gewicht und Preis gespeichert."
            else "Nährwerte: " + listOfNotNull(got.kcal?.let { "${Math.round(it)} kcal" }, got.nutrients.size.takeIf { it > 0 }?.let { "$it Nährwerte" }).joinToString(", "),
            style = Type.RowHint, color = if (got == null) Ink.Tertiary else BlockColors.Green,
        )
        if (got != null || input.typed["Searched"] != null) {
            listOf(AwayField.Kcal, AwayField.Protein, AwayField.Fat, AwayField.Carbs, AwayField.Fiber).chunked(2).forEach { pair ->
                Row(Modifier.fillMaxWidth().padding(top = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    pair.forEach { FieldBox(ui, it, Modifier.weight(1f)) }
                    if (pair.size == 1) Spacer(Modifier.weight(1f))
                }
            }
        }
        Spacer(Modifier.height(10.dp))
        NumPad { typeKey(ui, it) }
    } else if (dishes.isEmpty()) {
        Text("Noch keine Rezepte.", style = Type.RowHint, color = Ink.Tertiary)
        NewRecipe(creating, dishes, { creating = it }) { d -> kitchen.dishes = dishes + d; dishes = dishes + d; selectDish(d) }
    } else {
        Label("Rezept")
        dishes.forEach { d ->
            Choice(d.name, d.id == dish?.id, Modifier.fillMaxWidth().padding(top = 8.dp)) { selectDish(if (d.id == dish?.id) null else d) }
        }
        NewRecipe(creating, dishes, { creating = it }) { d -> kitchen.dishes = dishes + d; dishes = dishes + d; selectDish(d) }
        input.amounts.forEachIndexed { i, ing ->
            Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                Text(ing.name, style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                val a = ing.amount
                if (a == null) Text("nach Gefühl", style = Type.RowHint, color = Ink.Tertiary)
                else {
                    /**
                     * Ändert die Menge einer Zutat um Schritte.
                     *
                     * @param steps Anzahl Schritte, negativ = weniger
                     */
                    fun set(steps: Int) = ui.update { it.copy(amounts = it.amounts.toMutableList().also { l -> l[i] = ing.copy(amount = adjustAmount(a, ing.unit, steps)) }) }
                    TextAction("−", Ink.Secondary) { set(-1) }
                    Text("${formatAmount(a)} ${ing.unit}".trimEnd(), style = Type.Clock, color = Ink.Primary, modifier = Modifier.padding(horizontal = 14.dp))
                    TextAction("+", Ink.Secondary) { set(1) }
                }
            }
        }
        NotDeducted(kitchen.pantry, input.amounts)
        if (dish != null) {
            val cost = remember(input.amounts) { mealCost(input.amounts, store.prices) }
            Text(
                (cost.cents?.let { "Etwa ${formatEuro(it)}" } ?: "Preis unbekannt") +
                    if (cost.unknown.isEmpty()) "" else " · ohne Preis: ${cost.unknown.joinToString(", ")}",
                style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 10.dp),
            )
        }
    }
    Spacer(Modifier.height(20.dp))
    Box(
        Modifier.fillMaxWidth().height(56.dp).background(BlockColors.Yellow, RoundedCornerShape(4.dp)).clickable {
            store.record(
                meal, input.away, if (input.away) parseCents(input.typed["Price"].orEmpty()) else null, dish.takeIf { !input.away }, input.amounts,
                awayFacts(input.typed, input.extras).takeIf { input.away },
                input.typed["Name"], input.typed["Grams"]?.toIntOrNull(),
            )
            ui.close()
            ui.changed()
        },
        contentAlignment = Alignment.Center,
    ) { Label("Abhaken", color = Ink.Background) }
}

/**
 * Schnell ein Rezept anlegen: Name, Kochzeit und Zutaten wie im Küche-Tab.
 *
 * @param open true = aufgeklappt
 * @param dishes Rezepte
 * @param setOpen klappt auf oder zu
 * @param onCreated wird mit dem neuen Rezept aufgerufen
 */
@Composable
private fun NewRecipe(open: Boolean, dishes: List<Dish>, setOpen: (Boolean) -> Unit, onCreated: (Dish) -> Unit) {
    if (!open) {
        TextAction("+ Neues Rezept", BlockColors.Green) { setOpen(true) }
        return
    }
    DishEditor(
        Dish(newDishId(dishes), "", emptyList(), 20),
        onSave = { onCreated(it); setOpen(false) },
        onDelete = { setOpen(false) },
        onCancel = { setOpen(false) },
    )
}

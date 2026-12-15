package de.oscar.tagesplan.ui

import de.oscar.tagesplan.logic.Facts
import de.oscar.tagesplan.logic.Nutrient
import de.oscar.tagesplan.logic.newDishId
import de.oscar.tagesplan.logic.Dish
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.border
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
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.data.MealStore
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.TodoStore
import de.oscar.tagesplan.logic.Meal
import de.oscar.tagesplan.logic.REPEAT_LIMIT_MINUTES
import de.oscar.tagesplan.logic.adjustAmount
import de.oscar.tagesplan.logic.dinnerOn
import de.oscar.tagesplan.logic.formatAmount
import de.oscar.tagesplan.logic.formatEuro
import de.oscar.tagesplan.logic.mealCost
import de.oscar.tagesplan.logic.mealOpen
import de.oscar.tagesplan.logic.parseCents
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate
import java.time.LocalDateTime

/** Essens-Check für Heute und Sperrbildschirm-Karte: offene Auswahl und Änderungszähler. [onChanged] nach jedem Speichern. */
class MealUi(private val onChanged: () -> Unit = {}) {
    var open by mutableStateOf<Meal?>(null)
    var away by mutableStateOf(false)
    var version by mutableIntStateOf(0)
    fun changed() {
        version++
        onChanged()
    }
}

/** Teller (abschaltbar mit [plates], wenn sie woanders stehen) und darunter der Schieber der gerade offenen Mahlzeit (nur im Essensfenster). */
@Composable
fun MealCheck(ui: MealUi, now: LocalDateTime, plan: List<PlanBlock>, motion: Boolean, plates: Boolean = true) {
    val context = LocalContext.current
    val store = remember { MealStore(context) }
    val day = now.toLocalDate()
    val done = remember(now, ui.version) { Meal.entries.filter { store.done(it, day) }.toSet() }
    val open = remember(now, ui.version, plan) {
        val todos = TodoStore(context).load()
        val alarm = AlarmStore(context)
        // Solange der Wecker wiederholt, bleibt der Frühstücks-Knopf auch nach dem Fenster aktiv.
        val ringing = alarm.enabled && alarm.morning?.let { it.toLocalDate() == day && now.isBefore(it.plusMinutes(REPEAT_LIMIT_MINUTES)) } == true
        Meal.entries.filter { m ->
            mealOpen(plan, m, todos.firstOrNull { it.id == m.todoId }?.time, now.toLocalTime()) || (m == Meal.Breakfast && ringing && m !in done)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        if (plates) MealPlates(ui, now)
        open.forEach { m ->
            if (m in done) TextAction("${m.title} zurücknehmen", Ink.Tertiary) { store.undo(m); ui.changed() }
            else {
                Spacer(Modifier.height(12.dp))
                Label("${m.title} abhaken", color = Ink.Secondary)
                Spacer(Modifier.height(6.dp))
                MealSlider(m.title, motion) { away -> ui.away = away; ui.open = m }
            }
        }
    }
}

/** Die drei Teller ohne Beschriftung (Früh, Mittag, Abend von links), leuchtend wenn abgehakt. */
@Composable
fun MealPlates(ui: MealUi, now: LocalDateTime, size: Dp = 30.dp) {
    val context = LocalContext.current
    val store = remember { MealStore(context) }
    val done = remember(now, ui.version) { Meal.entries.filter { store.done(it, now.toLocalDate()) }.toSet() }
    Row(horizontalArrangement = Arrangement.spacedBy(size / 2)) {
        Meal.entries.forEach { m ->
            Plate(m in done, size, Modifier.semantics { contentDescription = m.title + if (m in done) " abgehakt" else " offen" })
        }
    }
}

@Composable
private fun Plate(lit: Boolean, diameter: Dp, modifier: Modifier) {
    Canvas(modifier.size(diameter)) {
        val r = size.minDimension / 2
        val color = if (lit) BlockColors.Yellow else Ink.Tertiary
        if (lit) drawCircle(color.copy(alpha = 0.22f), r * 1.25f)
        drawCircle(color, r, style = Stroke(2.dp.toPx()))
        drawCircle(color, r * 0.55f, style = if (lit) Fill else Stroke(1.dp.toPx()))
    }
}

/** Vollbild-Auswahl: auswärts (Preis über eigene Zifferntasten, ohne System-Tastatur) oder selbst gekocht (Rezept, Mengen). */
@Composable
fun MealSheet(ui: MealUi) {
    val meal = ui.open ?: return
    val context = LocalContext.current
    val store = remember { MealStore(context) }
    val kitchen = remember { KitchenStore(context) }
    var dishes by remember(meal) { mutableStateOf(kitchen.dishes) }
    var creating by remember(meal) { mutableStateOf(false) }
    var price by remember(meal) { mutableStateOf("") }
    // Auswärts: Preis, Kalorien und was sonst auf dem Schild steht; ein Zahlenblock schreibt in das gewählte Feld.
    var typed by remember(meal) { mutableStateOf(mapOf<AwayField, String>()) }
    var target by remember(meal) { mutableStateOf(AwayField.Kcal) }
    var extras by remember(meal) { mutableStateOf(mapOf<Nutrient, Double>()) }
    var read by remember(meal) { mutableStateOf(setOf<AwayField>()) }
    val scanner = rememberScanner { r ->
        val got = mapOf(
            AwayField.Kcal to r.kcal?.let { Math.round(it).toDouble() }, AwayField.Protein to r.nutrients[Nutrient.Protein], AwayField.Fat to r.fat,
            AwayField.Carbs to r.carbs, AwayField.Fiber to r.nutrients[Nutrient.Fiber],
        ).filterValues { it != null }
        typed = typed + got.mapValues { formatAmount(it.value!!) }
        read = got.keys
        extras = r.nutrients - Nutrient.Protein - Nutrient.Fiber
    }
    var dish by remember(meal) { mutableStateOf(if (meal == Meal.Dinner) dinnerOn(kitchen.dinner, dishes, LocalDate.now()) else null) }
    var amounts by remember(meal, dish?.id) { mutableStateOf(dish?.ingredients.orEmpty()) }
    val close = { ui.open = null }
    BackHandler(onBack = close)
    Column(
        Modifier.fillMaxSize().background(Ink.Background)
            .pointerInput(Unit) { detectTapGestures { } } // nichts darunter antippen
            .safeDrawingPadding().verticalScroll(rememberScrollState()).padding(horizontal = 28.dp, vertical = 20.dp),
    ) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(meal.title, style = Type.NextTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
            TextAction("Abbrechen", Ink.Secondary, close)
        }
        Label(if (ui.away) "Auswärts essen" else "Selber kochen", color = BlockColors.Yellow)
        Spacer(Modifier.height(18.dp))
        if (ui.away) {
            AwayField.entries.chunked(3).forEach { row ->
                Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { f ->
                        val value = typed[f].orEmpty()
                        Column(
                            Modifier.weight(1f).border(1.dp, if (f == target) BlockColors.Yellow else Ink.Hairline, RoundedCornerShape(4.dp))
                                .clickable { target = f }.padding(10.dp),
                        ) {
                            Label(f.label, color = if (f == target) BlockColors.Yellow else Ink.Tertiary)
                            Text(if (value.isEmpty()) "–" else value + " " + f.unit, style = Type.Clock, color = if (value.isEmpty()) Ink.Tertiary else Ink.Primary, maxLines = 1)
                            if (f in read) Text("gelesen", style = Type.RowHint, color = BlockColors.Green)
                        }
                    }
                }
            }
            ScanActions(scanner, "Nährwert-Schild")
            Text("Nicht Gelesenes oder Fehlendes schätzt die App nach den Kalorien. Alles lässt sich vor dem Abhaken korrigieren.", style = Type.RowHint, color = Ink.Tertiary)
            Spacer(Modifier.height(10.dp))
            listOf("123", "456", "789", ",0⌫").forEach { line ->
                Row(Modifier.fillMaxWidth()) {
                    line.forEach { key ->
                        Box(
                            Modifier.weight(1f).height(54.dp).clickable { typed = typed + (target to target.type(typed[target].orEmpty(), key)); read = read - target },
                            contentAlignment = Alignment.Center,
                        ) { Text(key.toString(), style = Type.Countdown.copy(fontSize = Type.NextTitle.fontSize), color = Ink.Primary) }
                    }
                }
            }
        } else if (dishes.isEmpty()) {
            Text("Noch keine Rezepte. Lege unten eins an, dann werden Vorrat und Preis mitgerechnet.", style = Type.RowHint, color = Ink.Tertiary)
            NewRecipe(creating, dishes, { creating = it }) { d -> kitchen.dishes = dishes + d; dishes = dishes + d; dish = d }
        } else {
            Label("Rezept")
            dishes.forEach { d ->
                Choice(d.name, d.id == dish?.id, Modifier.fillMaxWidth().padding(top = 8.dp)) { dish = if (d.id == dish?.id) null else d }
            }
            NewRecipe(creating, dishes, { creating = it }) { d -> kitchen.dishes = dishes + d; dishes = dishes + d; dish = d }
            amounts.forEachIndexed { i, ing ->
                Row(Modifier.fillMaxWidth().heightIn(min = 48.dp), verticalAlignment = Alignment.CenterVertically) {
                    Text(ing.name, style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                    val a = ing.amount
                    if (a == null) Text("nach Gefühl", style = Type.RowHint, color = Ink.Tertiary)
                    else {
                        fun set(steps: Int) { amounts = amounts.toMutableList().also { it[i] = ing.copy(amount = adjustAmount(a, ing.unit, steps)) } }
                        TextAction("−", Ink.Secondary) { set(-1) }
                        Text("${formatAmount(a)} ${ing.unit}".trimEnd(), style = Type.Clock, color = Ink.Primary, modifier = Modifier.padding(horizontal = 14.dp))
                        TextAction("+", Ink.Secondary) { set(1) }
                    }
                }
            }
            if (dish != null) {
                val cost = remember(amounts) { mealCost(amounts, store.prices) }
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
                    meal, ui.away, if (ui.away) parseCents(typed[AwayField.Price].orEmpty()) else null, dish.takeIf { !ui.away }, amounts,
                    awayFacts(typed, extras).takeIf { ui.away },
                )
                close()
                ui.changed()
            },
            contentAlignment = Alignment.Center,
        ) { Label("Abhaken", color = Ink.Background) }
    }
}

@Composable
private fun Choice(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).border(1.dp, if (selected) BlockColors.Yellow else Ink.Hairline, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick).semantics { contentDescription = text + if (selected) " gewählt" else "" }.padding(12.dp),
        contentAlignment = Alignment.Center,
    ) { Label(text, color = if (selected) BlockColors.Yellow else Ink.Secondary) }
}

/** Felder der Auswärts-Eingabe; [type] fügt eine Taste an (Preis in Cent-Schreibweise, Kalorien ganzzahlig). */
private enum class AwayField(val label: String, val unit: String) {
    Price("Preis", "€"), Kcal("Kalorien", "kcal"), Protein("Eiweiß", "g"), Fat("Fett", "g"), Carbs("Kohlenhydrate", "g"), Fiber("Ballaststoffe", "g");

    fun type(current: String, key: Char): String = when {
        key == '⌫' -> current.dropLast(1)
        key == ',' -> if (this == Kcal || current.isEmpty() || ',' in current) current else "$current,"
        this == Price -> (current + key).takeIf { parseCents(it) != null } ?: current
        this == Kcal -> if (current.length < 4) current + key else current
        else -> if (current.length < 6) current + key else current
    }
}

private fun awayFacts(typed: Map<AwayField, String>, extras: Map<Nutrient, Double>): Facts? {
    fun n(f: AwayField) = typed[f]?.replace(',', '.')?.toDoubleOrNull()
    val protein = n(AwayField.Protein)?.let { Nutrient.Protein to it }
    val fiber = n(AwayField.Fiber)?.let { Nutrient.Fiber to it }
    return Facts(n(AwayField.Kcal), n(AwayField.Fat), n(AwayField.Carbs), extras + listOfNotNull(protein, fiber)).takeIf { !it.isEmpty }
}

/** Schnell ein Rezept anlegen: Name, Kochzeit und Zutaten wie im Küche-Tab. */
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

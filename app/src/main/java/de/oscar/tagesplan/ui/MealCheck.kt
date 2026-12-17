package de.oscar.tagesplan.ui

import de.oscar.tagesplan.logic.formatCents
import androidx.activity.ComponentActivity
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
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
import androidx.lifecycle.SavedStateHandle
import androidx.lifecycle.ViewModel
import androidx.lifecycle.ViewModelProvider
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.data.MealStore
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.TodoStore
import de.oscar.tagesplan.logic.Currency
import de.oscar.tagesplan.logic.Dish
import de.oscar.tagesplan.logic.Facts
import de.oscar.tagesplan.logic.InputKind
import de.oscar.tagesplan.logic.Meal
import de.oscar.tagesplan.logic.MealInput
import de.oscar.tagesplan.logic.Nutrient
import de.oscar.tagesplan.logic.REPEAT_LIMIT_MINUTES
import de.oscar.tagesplan.logic.ScanResult
import de.oscar.tagesplan.logic.Snack
import de.oscar.tagesplan.logic.adjustAmount
import de.oscar.tagesplan.logic.notDeductible
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.dinnerOn
import de.oscar.tagesplan.logic.formatAmount
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.formatEuro
import de.oscar.tagesplan.logic.mealCost
import de.oscar.tagesplan.logic.mealOpen
import de.oscar.tagesplan.logic.newDishId
import de.oscar.tagesplan.logic.parseCents
import de.oscar.tagesplan.logic.recentSnacks
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate
import java.time.LocalDateTime

/** So lange bleibt eine offene Eingabe nach dem Zurückkehren (Entsperren, Galerie, Kamera) erhalten. */
private const val INPUT_KEEP_MS = 10 * 60 * 1000L

/**
 * Essens-Check für Heute und Sperrbildschirm-Karte: offene Eingabe und Änderungszähler. Ein ViewModel mit gespeichertem
 * Zustand: Kalorien, Preis und Auswahl überstehen Entsperren, Galerie, Kamera und Neuaufbau der Activity (seit 1.42.0).
 * [onChanged] nach jedem Speichern.
 */
class MealUi(private val saved: SavedStateHandle = SavedStateHandle()) : ViewModel() {
    var onChanged: () -> Unit = {}
    var input by mutableStateOf(MealInput.decode(saved.get<String>("input")))
        private set
    var version by mutableIntStateOf(0)
    private var touched = saved.get<Long>("touched") ?: 0L

    val open: Meal? get() = input.meal.takeIf { input.kind == InputKind.Meal }
    val away get() = input.away

    fun update(change: (MealInput) -> MealInput) {
        input = change(input)
        touched = System.currentTimeMillis()
        saved["input"] = input.encode()
        saved["touched"] = touched
    }

    fun openMeal(meal: Meal, away: Boolean, dish: Dish?) =
        update { MealInput(InputKind.Meal, meal, away, target = "Price", dishId = dish?.id, amounts = dish?.ingredients.orEmpty()) }

    /** [editing] = vorhandenen Snack ändern (Werte vorausgefüllt). */
    fun openSnack(editing: Snack? = null) = update {
        MealInput(
            InputKind.Snack, snackId = editing?.id,
            typed = editing?.let { mapOf("Kcal" to it.kcal.toString(), "Price" to formatCents(it.cents)) }.orEmpty(),
        )
    }

    fun close() = update { MealInput() }

    fun changed() {
        version++
        onChanged()
    }

    /** Eine liegengebliebene Eingabe (länger als [INPUT_KEEP_MS] nicht berührt) verwerfen. */
    fun dropStale(now: Long = System.currentTimeMillis()) {
        if (input.active && now - touched > INPUT_KEEP_MS) close()
    }
}

fun mealUiOf(activity: ComponentActivity): MealUi = ViewModelProvider(activity)[MealUi::class.java]

internal tailrec fun android.content.Context.componentActivity(): ComponentActivity? = when (this) {
    is ComponentActivity -> this
    is android.content.ContextWrapper -> baseContext.componentActivity()
    else -> null
}

/**
 * Teller (abschaltbar mit [plates]), darunter der Schieber der gerade offenen Mahlzeit (nur im Essensfenster) und der
 * Snack-Knopf (immer). [snackOnly] zeigt nur den Knopf (nachts); [snackList] listet die Snacks von heute (Heute-Tab).
 */
@Composable
fun MealCheck(ui: MealUi, now: LocalDateTime, plan: List<PlanBlock>, motion: Boolean, plates: Boolean = true, snackOnly: Boolean = false, snackList: Boolean = false) {
    val context = LocalContext.current
    if (!remember(now) { KitchenStore(context).kitchenOn }) return
    val store = remember { MealStore(context) }
    val kitchen = remember { KitchenStore(context) }
    val day = now.toLocalDate()
    val done = remember(now, ui.version) { Meal.entries.filter { store.done(it, day) }.toSet() }
    val open = remember(now, ui.version, plan, snackOnly) {
        if (snackOnly) return@remember emptyList<Meal>()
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
                MealSlider(m.title, motion) { away ->
                    ui.openMeal(m, away, if (m == Meal.Dinner) dinnerOn(kitchen.dinner, kitchen.dishes, day) else null)
                }
            }
        }
        // Snack: immer da, auch außerhalb des Essensfensters.
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier.size(60.dp).border(1.5.dp, BlockColors.Yellow, CircleShape).clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Snack eintragen") { ui.openSnack() }
                    .semantics { contentDescription = "Snack eintragen" },
                contentAlignment = Alignment.Center,
            ) { Text("+", style = Type.NextTitle, color = BlockColors.Yellow) }
        }
        if (snackList) {
            val today = remember(now, ui.version) { store.snacks.filter { it.day == day }.sortedBy { it.time } }
            today.forEach { s ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClickLabel = "Snack ändern") { ui.openSnack(s) }, verticalAlignment = Alignment.CenterVertically) {
                    Label("Snack" + (s.time?.let { " · " + formatClock(it) } ?: ""), color = Ink.Secondary)
                    Spacer(Modifier.weight(1f))
                    Text("${s.kcal} kcal · ${formatEuro(s.cents)}" + if (s.edited) " · bearbeitet" else "", style = Type.RowHint, color = Ink.Secondary)
                }
            }
        }
    }
}

/** Die drei Teller ohne Beschriftung (Früh, Mittag, Abend von links), leuchtend wenn abgehakt. */
@Composable
fun MealPlates(ui: MealUi, now: LocalDateTime, size: Dp = 30.dp) {
    val context = LocalContext.current
    if (!remember(now) { KitchenStore(context).kitchenOn }) return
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

/** Felder der Eingabe; [type] fügt eine Taste an (Preis in Cent-Schreibweise, Kalorien ganzzahlig). */
internal enum class AwayField(val label: String, val unit: String) {
    Price("Preis", ""), Grams("Gewicht", "g"), Kcal("Kalorien", "kcal"), Protein("Eiweiß", "g"), Fat("Fett", "g"), Carbs("Kohlenhydrate", "g"), Fiber("Ballaststoffe", "g");

    /** Auswärts stehen nur Preis und Gewicht zur Eingabe; die Nährwerte kommen vom Foto (Kalorien beim Snack von Hand). */
    val unitLabel get() = if (this == Price) Currency.symbol else unit

    fun type(current: String, key: Char): String = when {
        key == '⌫' -> current.dropLast(1)
        key == ',' -> if (this == Kcal || this == Grams || current.isEmpty() || ',' in current) current else "$current,"
        this == Price -> (current + key).takeIf { parseCents(it) != null } ?: current
        this == Kcal -> if (current.length < 4) current + key else current
        this == Grams -> if (current.length < 4) current + key else current
        else -> if (current.length < 6) current + key else current
    }
}

/** Gelesenes als Vorschlag in die Eingabe (Meal: alle Felder, Snack: nur Kalorien); bestätigt wird mit dem Knopf. */
private fun applyScan(input: MealInput, r: ScanResult): MealInput {
    val got = if (input.kind == InputKind.Snack) mapOf(AwayField.Kcal to r.kcal?.let { Math.round(it).toDouble() })
    else mapOf(
        AwayField.Kcal to r.kcal?.let { Math.round(it).toDouble() }, AwayField.Protein to r.nutrients[Nutrient.Protein], AwayField.Fat to r.fat,
        AwayField.Carbs to r.carbs, AwayField.Fiber to r.nutrients[Nutrient.Fiber],
    )
    val found = got.filterValues { it != null }
    return input.copy(
        typed = input.typed + found.entries.associate { it.key.name to formatAmount(it.value!!) },
        read = found.keys.map { it.name }.toSet(),
        extras = if (input.kind == InputKind.Snack) input.extras else r.nutrients - Nutrient.Protein - Nutrient.Fiber,
    )
}

internal fun awayFacts(typed: Map<String, String>, extras: Map<Nutrient, Double>): Facts? {
    fun n(f: AwayField) = typed[f.name]?.replace(',', '.')?.toDoubleOrNull()
    val protein = n(AwayField.Protein)?.let { Nutrient.Protein to it }
    val fiber = n(AwayField.Fiber)?.let { Nutrient.Fiber to it }
    return Facts(n(AwayField.Kcal), n(AwayField.Fat), n(AwayField.Carbs), extras + listOfNotNull(protein, fiber)).takeIf { !it.isEmpty }
}

/**
 * Vollbild-Eingabe (Essen oder Snack): Zifferntasten ohne System-Tastatur, Kamera-Knopf neben dem Preis. Der Stand liegt
 * im [MealUi] und überlebt Entsperren, Galerie und Kamera.
 */
@Composable
fun MealSheet(ui: MealUi) {
    val input = ui.input
    if (!input.active) return
    val context = LocalContext.current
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

@Composable
private fun NumPad(onKey: (Char) -> Unit) {
    listOf("123", "456", "789", ",0⌫").forEach { line ->
        Row(Modifier.fillMaxWidth()) {
            line.forEach { key ->
                Box(Modifier.weight(1f).height(54.dp).clickable { onKey(key) }, contentAlignment = Alignment.Center) {
                    Text(key.toString(), style = Type.Countdown.copy(fontSize = Type.NextTitle.fontSize), color = Ink.Primary)
                }
            }
        }
    }
}

private fun typeKey(ui: MealUi, key: Char) = ui.update {
    val field = AwayField.valueOf(it.target)
    it.copy(typed = it.typed + (it.target to field.type(it.typed[it.target].orEmpty(), key)), read = it.read - it.target)
}

@Composable
private fun FieldBox(ui: MealUi, f: AwayField, modifier: Modifier) {
    val input = ui.input
    val value = input.typed[f.name].orEmpty()
    Column(
        modifier.border(1.dp, if (f.name == input.target) BlockColors.Yellow else Ink.Hairline, RoundedCornerShape(4.dp))
            .clickable { ui.update { it.copy(target = f.name) } }.padding(10.dp),
    ) {
        Label(f.label, color = if (f.name == input.target) BlockColors.Yellow else Ink.Tertiary)
        Text(if (value.isEmpty()) "–" else value + " " + f.unitLabel, style = Type.Clock, color = if (value.isEmpty()) Ink.Tertiary else Ink.Primary, maxLines = 1)
        if (f.name in input.read) Text("gelesen", style = Type.RowHint, color = BlockColors.Green)
    }
}

/** Kamera und Galerie als Felder neben dem Preis. */
@Composable
private fun PhotoBox(label: String, enabled: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp)).clickable(enabled = enabled, onClick = onClick).padding(10.dp),
        contentAlignment = Alignment.Center,
    ) { Label(label, color = BlockColors.Green) }
}

@Composable
private fun MealBody(ui: MealUi, scanner: Scanner, store: MealStore, kitchen: KitchenStore) {
    val input = ui.input
    val meal = input.meal ?: return
    var dishes by remember(meal) { mutableStateOf(kitchen.dishes) }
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
        Text("Noch keine Rezepte. Lege unten eins an, dann werden Vorrat und Preis mitgerechnet.", style = Type.RowHint, color = Ink.Tertiary)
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

/** Snack: Kalorien und Preis (Preis optional, Standard 0), Schnellauswahl der letzten, Foto der Nährwerttabelle. */
@Composable
private fun SnackBody(ui: MealUi, scanner: Scanner, store: MealStore) {
    val input = ui.input
    val old = remember(input.snackId) { input.snackId?.let { id -> store.snacks.firstOrNull { it.id == id } } }
    val recent = remember { recentSnacks(store.snacks) }
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text("Snack", style = Type.NextTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
        TextAction("Abbrechen", Ink.Secondary, ui::close)
    }
    Label(if (old != null) "Ändern" else "Kalorien und Preis", color = BlockColors.Yellow)
    Spacer(Modifier.height(14.dp))
    if (old == null && recent.isNotEmpty()) {
        Label("Zuletzt")
        Row(Modifier.fillMaxWidth().padding(vertical = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.take(3).forEach { s ->
                Choice("${s.kcal} kcal · ${formatEuro(s.cents)}", false, Modifier.weight(1f)) {
                    ui.update { it.copy(typed = it.typed + mapOf("Kcal" to s.kcal.toString(), "Price" to formatCents(s.cents)), read = emptySet()) }
                }
            }
        }
        if (recent.size > 3) Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            recent.drop(3).forEach { s ->
                Choice("${s.kcal} kcal · ${formatEuro(s.cents)}", false, Modifier.weight(1f)) {
                    ui.update { it.copy(typed = it.typed + mapOf("Kcal" to s.kcal.toString(), "Price" to formatCents(s.cents)), read = emptySet()) }
                }
            }
            if (recent.size == 4) Box(Modifier.weight(1f))
        }
    }
    Row(Modifier.fillMaxWidth().padding(bottom = 8.dp), horizontalArrangement = Arrangement.spacedBy(8.dp)) {
        FieldBox(ui, AwayField.Kcal, Modifier.weight(1f))
        FieldBox(ui, AwayField.Price, Modifier.weight(1f))
    }
    ScanActions(scanner, "Nährwerttabelle")
    Text("Das Foto liest die Kalorien als Vorschlag, meist je 100 g: bitte prüfen. Preis leer = 0.", style = Type.RowHint, color = Ink.Tertiary)
    Spacer(Modifier.height(10.dp))
    NumPad { typeKey(ui, it) }
    Spacer(Modifier.height(20.dp))
    val kcal = input.typed["Kcal"]?.toIntOrNull() ?: 0
    val cents = parseCents(input.typed["Price"].orEmpty()) ?: 0
    Box(
        Modifier.fillMaxWidth().height(56.dp).background(if (kcal > 0 || cents > 0) BlockColors.Yellow else Ink.Tertiary, RoundedCornerShape(4.dp)).clickable {
            if (kcal > 0 || cents > 0) {
                if (old != null) store.replaceSnack(old, old.copy(kcal = kcal, cents = cents)) else store.addSnack(kcal, cents)
                ui.close()
                ui.changed()
            }
        },
        contentAlignment = Alignment.Center,
    ) { Label(if (old != null) "Speichern" else "Eintragen", color = Ink.Background) }
    if (old != null) TextAction("Löschen", BlockColors.Red) { store.replaceSnack(old, null); ui.close(); ui.changed() }
}

@Composable
internal fun NotDeducted(pantry: List<Ingredient>, amounts: List<Ingredient>) {
    val names = notDeductible(pantry, amounts)
    if (names.isNotEmpty()) {
        Text("Wird nicht vom Vorrat abgezogen: ${names.joinToString(", ")}", style = Type.RowHint, color = BlockColors.Orange, modifier = Modifier.padding(top = 8.dp))
    }
}

@Composable
internal fun Choice(text: String, selected: Boolean, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.heightIn(min = 48.dp).border(1.dp, if (selected) BlockColors.Yellow else Ink.Hairline, RoundedCornerShape(4.dp))
            .clickable(onClick = onClick).semantics { contentDescription = text + if (selected) " gewählt" else "" }.padding(12.dp),
        contentAlignment = Alignment.Center,
    ) { Label(text, color = if (selected) BlockColors.Yellow else Ink.Secondary) }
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

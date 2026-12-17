package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.PlanBlock
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/**
 * Zutat im Vorrat, in einem Rezept oder auf der Einkaufsliste. [amount] null = Menge egal („vorhanden“).
 * Nur im Vorrat (seit 1.32.0): [stock] von Hand gesetzter Stand (überstimmt die Zahl, wenn sie nicht mehr stimmt),
 * [staple] Standardsache, die immer da sein soll, [minimum] ihre Mindestmenge (gleiche Einheit).
 */
data class Ingredient(
    val name: String,
    val amount: Double? = null,
    val unit: String = "",
    val stock: Stock? = null,
    val staple: Boolean = false,
    val minimum: Double? = null,
    val category: String = "",
)

/** Von Hand gesetzter Stand einer Zutat im Vorrat. Namen nie ändern (gespeichert). */
enum class Stock(val label: String) { Plenty("viel"), Low("wenig"), Empty("leer") }

/** Gericht: Zutaten und Kochzeit in Minuten. [id] nie ändern (Auswahl für den Abend). */
data class Dish(val id: String, val name: String, val ingredients: List<Ingredient>, val cookMinutes: Int)

/** Gericht für den Abend gilt nur für [day]; am nächsten Tag ist wieder keins gewählt. */
data class DinnerChoice(val dishId: String, val day: LocalDate)

const val DEFAULT_READY_THRESHOLD = 2
val DefaultKitchenReminder: LocalTime = LocalTime.of(16, 0)

private val Units = listOf("g", "kg", "ml", "l", "EL", "TL", "Stk", "Scheibe", "Scheiben", "Prise", "Dose", "Dosen", "Pck", "Bund", "Glas")

private fun key(name: String) = name.trim().lowercase(Locale.GERMAN)

/** Grundeinheit und Faktor: Stück und Scheiben zählen gleich, kg→g, l→ml. */
private fun countUnit(unit: String): Pair<String, Double> = when (val u = unit.trim().lowercase(Locale.GERMAN)) {
    "kg" -> "g" to 1000.0
    "l" -> "ml" to 1000.0
    "", "stk", "scheibe", "scheiben" -> "stk" to 1.0
    "dosen" -> "dose" to 1.0
    else -> u to 1.0
}

/** [amount] in [from] umgerechnet nach [to]; null, wenn die Einheiten nicht zusammenpassen (z. B. Pck und Scheiben). */
fun convertAmount(amount: Double, from: String, to: String): Double? {
    val (a, fa) = countUnit(from)
    val (b, fb) = countUnit(to)
    return if (a == b) Math.round(amount * fa / fb * 1000) / 1000.0 else null
}

private val ToastNames = setOf("toastbrot", "buttertoast", "sandwichtoast")

/** Name zum Abgleichen: ohne vorangestelltes „Scheiben“ (ältere Einträge) und mit „Toastbrot“ = „Toast“. */
private fun stockName(name: String) = key(name).removePrefix("scheiben ").removePrefix("scheibe ").let { if (it in ToastNames) "toast" else it }

/** Stelle der Zutat im Vorrat: erst der genaue Name, sonst der angeglichene; -1 = nicht da. */
fun pantryIndex(pantry: List<Ingredient>, name: String): Int =
    pantry.indexOfFirst { key(it.name) == key(name) }.takeIf { it >= 0 } ?: pantry.indexOfFirst { stockName(it.name) == stockName(name) }

/** Verwendete Zutaten, die sich nicht abbuchen lassen, mit Grund (für den Hinweis beim Eintragen). */
fun notDeductible(pantry: List<Ingredient>, used: List<Ingredient>): List<String> = used.mapNotNull { u ->
    val amount = u.amount?.takeIf { it > 0 } ?: return@mapNotNull null
    val have = pantry.getOrNull(pantryIndex(pantry, u.name)) ?: return@mapNotNull "${u.name} (nicht im Vorrat)"
    when {
        have.amount == null -> "${u.name} (Vorrat ohne Menge)"
        convertAmount(amount, u.unit, have.unit) == null -> "${u.name} (Vorrat in ${have.unit.ifEmpty { "Stück" }})"
        else -> null
    }
}

/** „250 g Nudeln“, „3 Eier“, „Milch“, „0,5 l Milch“ → Zutat. null bei leerem Text. */
fun parseIngredient(text: String): Ingredient? {
    val parts = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    val amount = parts[0].replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return Ingredient(parts.joinToString(" "))
    val unit = parts.getOrNull(1)?.let { u -> Units.firstOrNull { it.equals(u, ignoreCase = true) } }
    val name = parts.drop(if (unit != null) 2 else 1).joinToString(" ")
    return if (name.isEmpty()) Ingredient(parts.joinToString(" ")) else Ingredient(name, amount, unit.orEmpty())
}

private val AmountText = Regex("(\\d+(?:[.,]\\d+)?)\\s*(\\p{L}*)\\.?")

/**
 * Zutat aus den zwei Feldern des Rezept-Editors: Name und Menge („250 g“, „250g“, „2“, leer = ohne Menge).
 * null, wenn die Menge nicht lesbar ist oder die Einheit nicht zu [Units] gehört.
 */
fun ingredientFrom(name: String, amount: String): Ingredient? {
    if (amount.isBlank()) return Ingredient(name.trim())
    val m = AmountText.matchEntire(amount.trim()) ?: return null
    val number = m.groupValues[1].replace(',', '.').toDouble().takeIf { it > 0 } ?: return null
    val typed = m.groupValues[2]
    val unit = if (typed.isEmpty()) "" else Units.firstOrNull { it.equals(typed, ignoreCase = true) } ?: return null
    return Ingredient(name.trim(), number, unit)
}

fun formatAmount(a: Double): String = if (a == Math.floor(a)) a.toLong().toString() else "%.2f".format(Locale.GERMAN, a).trimEnd('0').trimEnd(',')

fun formatIngredient(i: Ingredient): String =
    listOfNotNull(i.amount?.let(::formatAmount), i.unit.ifEmpty { null }, i.name).joinToString(" ")

/** Menge, mit der gerechnet wird: „leer“ = 0, „viel“ = genug (null), sonst die Zahl. */
fun effectiveAmount(i: Ingredient): Double? = when (i.stock) {
    Stock.Empty -> 0.0
    Stock.Plenty -> null
    else -> i.amount
}

/** Standardsache unter ihrer Mindestmenge (oder von Hand auf wenig/leer gesetzt). */
fun isLow(i: Ingredient): Boolean = i.staple && when (i.stock) {
    Stock.Empty, Stock.Low -> true
    Stock.Plenty -> false
    null -> i.amount != null && (i.amount <= 1e-9 || (i.minimum != null && i.amount < i.minimum - 1e-9))
}

/** Nachkaufen: knappe Standardsachen, Menge bis zur Mindestmenge (bei wenig/leer die ganze Mindestmenge). */
fun restockList(pantry: List<Ingredient>): List<Ingredient> = pantry.filter(::isLow).map { i ->
    val need = when {
        i.minimum == null -> null
        i.stock == null && i.amount != null -> i.minimum - i.amount
        else -> i.minimum
    }
    Ingredient(i.name, need?.takeIf { it > 1e-9 }, i.unit)
}

/** Standardsachen, die in [after] knapp sind und es in [before] noch nicht waren (dann kommt eine Benachrichtigung). */
fun newlyLow(before: List<Ingredient>, after: List<Ingredient>): List<Ingredient> =
    after.filter { a -> isLow(a) && before.none { key(it.name) == key(a.name) && isLow(it) } }

/** Stand einer Zutat von Hand setzen; „leer“ setzt auch die Zahl auf 0. */
fun setStock(pantry: List<Ingredient>, name: String, stock: Stock?): List<Ingredient> = pantry.map {
    if (key(it.name) != key(name)) it
    else it.copy(stock = stock, amount = if (stock == Stock.Empty && it.amount != null) 0.0 else it.amount)
}

/** Zutat im Vorrat ersetzen (Bearbeiten), gefunden über den alten Namen. */
fun replaceInPantry(pantry: List<Ingredient>, oldName: String, item: Ingredient): List<Ingredient> =
    pantry.map { if (key(it.name) == key(oldName)) item else it }

/**
 * Gekocht: die verwendeten Mengen vom Vorrat abziehen (passende Zutat, Einheit umgerechnet), nie unter 0. Zutaten ohne
 * Zahl im Vorrat oder in unvereinbarer Einheit bleiben unverändert ([notDeductible] nennt sie).
 */
fun cook(pantry: List<Ingredient>, used: List<Ingredient>): List<Ingredient> = used.fold(pantry) { acc, use ->
    val i = pantryIndex(acc, use.name)
    val have = acc.getOrNull(i) ?: return@fold acc
    if (use.amount == null || have.amount == null || have.stock == Stock.Empty) return@fold acc
    val minus = convertAmount(use.amount, use.unit, have.unit) ?: return@fold acc
    acc.toMutableList().also { it[i] = have.copy(amount = (Math.round((have.amount - minus) * 1000) / 1000.0).coerceAtLeast(0.0)) }
}

/** Schrittweite für Plus/Minus beim Anpassen einer Menge. */
fun amountStep(unit: String): Double = when (unit.lowercase(Locale.GERMAN)) {
    "g", "ml" -> 25.0
    "kg", "l" -> 0.1
    else -> 1.0
}

/** Menge um [steps] Schritte ändern, nie unter 0, auf die Schrittweite gerundet. */
fun adjustAmount(amount: Double, unit: String, steps: Int): Double {
    val step = amountStep(unit)
    return Math.round(((Math.round((amount + steps * step) / step) * step).coerceAtLeast(0.0)) * 1000) / 1000.0
}

/**
 * Was für [dish] fehlt, mit fehlender Menge. Vorrat ohne Menge zählt als genug.
 * shortcut: verschiedene Einheiten (g/kg) werden nicht umgerechnet und gelten als vorhanden; umrechnen, falls das stört.
 */
fun missingFor(dish: Dish, pantry: List<Ingredient>): List<Ingredient> = dish.ingredients.mapNotNull { need ->
    val have = pantry.firstOrNull { key(it.name) == key(need.name) } ?: return@mapNotNull need
    val amount = effectiveAmount(have)
    if (amount != null && amount <= 1e-9) return@mapNotNull need // leer
    if (need.amount == null || amount == null || have.unit != need.unit) return@mapNotNull null
    val rest = need.amount - amount
    if (rest > 1e-9) need.copy(amount = rest) else null
}

fun isReady(dish: Dish, pantry: List<Ingredient>) = missingFor(dish, pantry).isEmpty()

/**
 * Einkaufsliste: knappe Standardsachen ([restockList]), was dem Gericht für heute Abend fehlt, und, solange weniger als
 * [threshold] Gerichte kochbereit sind, was den nächstbesten Gerichten (am wenigsten fehlt) fehlt, bis genug kochbereit
 * wären. Gleiche Zutaten werden zusammengefasst.
 */
fun shoppingList(dishes: List<Dish>, pantry: List<Ingredient>, threshold: Int, dinner: Dish? = null, extra: List<Ingredient> = emptyList()): List<Ingredient> {
    val notReady = dishes.map { it to missingFor(it, pantry) }.filter { it.second.isNotEmpty() }
    val readyCount = dishes.size - notReady.size
    val chosen = notReady.filter { it.first.id == dinner?.id } +
        notReady.filter { it.first.id != dinner?.id }.sortedBy { it.second.size }.take((threshold - readyCount).coerceAtLeast(0))
    // [extra]: von Hand dazugelegt (seit 1.33.0 per Tipp auf einen Nährwert-Vorschlag), bleibt bis zum Abhaken.
    return (restockList(pantry) + chosen.flatMap { it.second } + extra).fold(listOf()) { acc, i -> addTo(acc, i, max = true) }
}

/** Fügt [item] hinzu: gleiche Zutat und Einheit → Mengen zusammen (bei [max] die größere), sonst ersetzt bzw. neu. */
private fun addTo(list: List<Ingredient>, item: Ingredient, max: Boolean = false): List<Ingredient> {
    val i = list.indexOfFirst { key(it.name) == key(item.name) }
    if (i < 0) return list + item
    val old = list[i]
    val merged = when {
        old.unit != item.unit || old.amount == null || item.amount == null -> item
        max -> old.copy(amount = maxOf(old.amount, item.amount))
        else -> old.copy(amount = old.amount + item.amount)
    }
    return list.toMutableList().also { it[i] = merged }
}

/**
 * Gekauftes in den Vorrat (abgehakte Einkaufsliste, Eingabe von Hand). Gleiche Zutat und Einheit → Mengen zusammen
 * (ein „leer“ zählt als 0); der von Hand gesetzte Stand gilt danach nicht mehr, Standardsache und Mindestmenge bleiben.
 * Vorbereitet für den Kassenbon-Scan: die geprüften Posten des Prüf-Bildschirms gehen ebenfalls hierüber.
 */
fun addToPantry(pantry: List<Ingredient>, items: List<Ingredient>): List<Ingredient> = items.fold(pantry) { acc, bought ->
    val i = pantryIndex(acc, bought.name)
    if (i < 0) return@fold acc + bought.copy(stock = null)
    val old = acc[i]
    val converted = bought.amount?.let { convertAmount(it, bought.unit, old.unit) }
    val item = if (converted == null) bought else bought.copy(amount = converted, unit = old.unit)
    val base = if (old.stock == Stock.Empty) 0.0 else old.amount
    val merged = when {
        item.amount == null -> old.copy(stock = null)
        old.unit != item.unit || base == null -> old.copy(amount = item.amount, unit = item.unit, stock = null)
        else -> old.copy(amount = base + item.amount, stock = null)
    }
    acc.toMutableList().also { it[i] = merged }
}

fun usedUp(pantry: List<Ingredient>, name: String) = pantry.filter { key(it.name) != key(name) }

fun dinnerOn(choice: DinnerChoice?, dishes: List<Dish>, day: LocalDate): Dish? =
    choice?.takeIf { it.day == day }?.let { c -> dishes.firstOrNull { it.id == c.dishId } }

/** Koch-Block am Namensanfang erkannt („Kochen …“). */
fun isCookBlock(block: PlanBlock) = block.title.trim().startsWith("Kochen", ignoreCase = true)

fun dinnerHint(dish: Dish?): String? = dish?.let { "Heute: ${it.name} · ${it.cookMinutes} Min Kochzeit" }

/** Einkaufs-Eintrag im Tagesplan (am Koch-Block), wenn Standardsachen knapp sind. */
fun restockHint(restock: List<Ingredient>): String? =
    restock.takeIf { it.isNotEmpty() }?.let { "Einkaufen: " + it.joinToString(", ") { i -> i.name } }

/** Hinweis am Koch-Block: Gericht für heute und Einkaufs-Eintrag, je eine Zeile. */
fun kitchenHint(dish: Dish?, restock: List<Ingredient>): String? =
    listOfNotNull(dinnerHint(dish), restockHint(restock)).joinToString("\n").ifEmpty { null }

fun newDishId(dishes: List<Dish>): String =
    generateSequence(1) { it + 1 }.map { "dish$it" }.first { id -> dishes.none { it.id == id } }

// Speicherformat: eine Zeile pro Eintrag, Felder mit Tab, Zutaten eines Gerichts mit „;“, Teile einer Zutat mit „|“.
private fun clean(s: String) = s.replace(Regex("[\t\n;|]"), " ").trim()

// Seit 1.32.0 drei Felder mehr (Stand, Standardsache, Mindestmenge); ältere Einträge haben nur drei und lesen sich weiter.
private fun encodeIngredient(i: Ingredient): String {
    val base = listOf(clean(i.name), i.amount?.toString().orEmpty(), clean(i.unit)).joinToString("|")
    val extra = listOf(i.stock?.name.orEmpty(), if (i.staple) "1" else "", i.minimum?.toString().orEmpty(), clean(i.category))
    return if (extra.all(String::isEmpty)) base else base + "|" + extra.joinToString("|")
}

private fun decodeIngredient(s: String): Ingredient = s.split('|').let {
    Ingredient(
        it[0], it[1].takeIf(String::isNotEmpty)?.toDouble(), it[2],
        stock = it.getOrNull(3)?.takeIf(String::isNotEmpty)?.let(Stock::valueOf),
        staple = it.getOrNull(4) == "1",
        minimum = it.getOrNull(5)?.takeIf(String::isNotEmpty)?.toDouble(),
        category = it.getOrNull(6).orEmpty(),
    )
}

fun encodePantry(items: List<Ingredient>) = items.joinToString("\n", transform = ::encodeIngredient)

fun decodePantry(text: String): List<Ingredient>? = runCatching {
    text.lines().filter { it.isNotBlank() }.map(::decodeIngredient)
}.getOrNull()

fun encodeDishes(dishes: List<Dish>) = dishes.joinToString("\n") { d ->
    listOf(d.id, clean(d.name), d.cookMinutes.toString(), d.ingredients.joinToString(";", transform = ::encodeIngredient)).joinToString("\t")
}

fun decodeDishes(text: String): List<Dish>? = runCatching {
    text.lines().filter { it.isNotBlank() }.map { line ->
        val f = line.split('\t')
        Dish(f[0], f[1], f.getOrElse(3) { "" }.split(';').filter { it.isNotEmpty() }.map(::decodeIngredient), f[2].toInt())
    }
}.getOrNull()

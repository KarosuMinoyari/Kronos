package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.PlanBlock
import java.time.LocalDate
import java.time.LocalTime
import java.util.Locale

/** Zutat im Vorrat, in einem Gericht oder auf der Einkaufsliste. [amount] null = Menge egal („vorhanden“). */
data class Ingredient(val name: String, val amount: Double? = null, val unit: String = "")

/** Gericht: Zutaten und Kochzeit in Minuten. [id] nie ändern (Auswahl für den Abend). */
data class Dish(val id: String, val name: String, val ingredients: List<Ingredient>, val cookMinutes: Int)

/** Gericht für den Abend gilt nur für [day]; am nächsten Tag ist wieder keins gewählt. */
data class DinnerChoice(val dishId: String, val day: LocalDate)

const val DEFAULT_READY_THRESHOLD = 2
val DefaultKitchenReminder: LocalTime = LocalTime.of(16, 0)

val SampleDishes = listOf(
    Dish("pasta", "Pasta mit Tomatensauce", listOf(Ingredient("Nudeln", 250.0, "g"), Ingredient("Tomaten", 1.0, "Dose"), Ingredient("Zwiebel", 1.0), Ingredient("Olivenöl")), 20),
    Dish("reis", "Reis mit Gemüse", listOf(Ingredient("Reis", 150.0, "g"), Ingredient("Gemüse", 300.0, "g"), Ingredient("Sojasauce")), 25),
    Dish("omelett", "Omelett", listOf(Ingredient("Eier", 3.0), Ingredient("Milch"), Ingredient("Käse")), 10),
)

private val Units = listOf("g", "kg", "ml", "l", "EL", "TL", "Stk", "Prise", "Dose", "Dosen", "Pck", "Bund", "Glas")

private fun key(name: String) = name.trim().lowercase(Locale.GERMAN)

/** „250 g Nudeln“, „3 Eier“, „Milch“, „0,5 l Milch“ → Zutat. null bei leerem Text. */
fun parseIngredient(text: String): Ingredient? {
    val parts = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
    if (parts.isEmpty()) return null
    val amount = parts[0].replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return Ingredient(parts.joinToString(" "))
    val unit = parts.getOrNull(1)?.let { u -> Units.firstOrNull { it.equals(u, ignoreCase = true) } }
    val name = parts.drop(if (unit != null) 2 else 1).joinToString(" ")
    return if (name.isEmpty()) Ingredient(parts.joinToString(" ")) else Ingredient(name, amount, unit.orEmpty())
}

fun formatAmount(a: Double): String = if (a == Math.floor(a)) a.toLong().toString() else "%.2f".format(Locale.GERMAN, a).trimEnd('0').trimEnd(',')

fun formatIngredient(i: Ingredient): String =
    listOfNotNull(i.amount?.let(::formatAmount), i.unit.ifEmpty { null }, i.name).joinToString(" ")

/**
 * Was für [dish] fehlt, mit fehlender Menge. Vorrat ohne Menge zählt als genug.
 * shortcut: verschiedene Einheiten (g/kg) werden nicht umgerechnet und gelten als vorhanden; umrechnen, falls das stört.
 */
fun missingFor(dish: Dish, pantry: List<Ingredient>): List<Ingredient> = dish.ingredients.mapNotNull { need ->
    val have = pantry.firstOrNull { key(it.name) == key(need.name) } ?: return@mapNotNull need
    if (need.amount == null || have.amount == null || have.unit != need.unit) return@mapNotNull null
    val rest = need.amount - have.amount
    if (rest > 1e-9) need.copy(amount = rest) else null
}

fun isReady(dish: Dish, pantry: List<Ingredient>) = missingFor(dish, pantry).isEmpty()

/**
 * Einkaufsliste: was dem Gericht für heute Abend fehlt, und, solange weniger als [threshold] Gerichte kochbereit sind,
 * was den nächstbesten Gerichten (am wenigsten fehlt) fehlt, bis genug kochbereit wären. Gleiche Zutaten werden zusammengefasst.
 */
fun shoppingList(dishes: List<Dish>, pantry: List<Ingredient>, threshold: Int, dinner: Dish? = null): List<Ingredient> {
    val notReady = dishes.map { it to missingFor(it, pantry) }.filter { it.second.isNotEmpty() }
    val readyCount = dishes.size - notReady.size
    val chosen = notReady.filter { it.first.id == dinner?.id } +
        notReady.filter { it.first.id != dinner?.id }.sortedBy { it.second.size }.take((threshold - readyCount).coerceAtLeast(0))
    return chosen.flatMap { it.second }.fold(listOf()) { acc, i -> addTo(acc, i, max = true) }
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
 * Gekauftes in den Vorrat (abgehakte Einkaufsliste). Vorbereitet für den Kassenbon-Scan: die geprüften Posten
 * des Prüf-Bildschirms gehen ebenfalls hierüber.
 */
fun addToPantry(pantry: List<Ingredient>, items: List<Ingredient>): List<Ingredient> = items.fold(pantry) { acc, i -> addTo(acc, i) }

fun usedUp(pantry: List<Ingredient>, name: String) = pantry.filter { key(it.name) != key(name) }

fun dinnerOn(choice: DinnerChoice?, dishes: List<Dish>, day: LocalDate): Dish? =
    choice?.takeIf { it.day == day }?.let { c -> dishes.firstOrNull { it.id == c.dishId } }

/** Koch-Block am Namensanfang erkannt („Kochen …“). */
fun isCookBlock(block: PlanBlock) = block.title.trim().startsWith("Kochen", ignoreCase = true)

fun dinnerHint(dish: Dish?): String? = dish?.let { "Heute: ${it.name} · ${it.cookMinutes} Min Kochzeit" }

fun newDishId(dishes: List<Dish>): String =
    generateSequence(1) { it + 1 }.map { "dish$it" }.first { id -> dishes.none { it.id == id } }

// Speicherformat: eine Zeile pro Eintrag, Felder mit Tab, Zutaten eines Gerichts mit „;“, Teile einer Zutat mit „|“.
private fun clean(s: String) = s.replace(Regex("[\t\n;|]"), " ").trim()

private fun encodeIngredient(i: Ingredient) = listOf(clean(i.name), i.amount?.toString().orEmpty(), clean(i.unit)).joinToString("|")

private fun decodeIngredient(s: String): Ingredient = s.split('|').let { Ingredient(it[0], it[1].takeIf(String::isNotEmpty)?.toDouble(), it[2]) }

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

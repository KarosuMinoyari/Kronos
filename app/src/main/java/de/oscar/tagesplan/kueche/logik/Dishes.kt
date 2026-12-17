/*
 * Rezepte, Einkaufsliste und Hinweise.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.Ingredients.key
import de.oscar.tagesplan.kueche.logik.Pantry.addTo
import de.oscar.tagesplan.kueche.logik.Pantry.effectiveAmount
import de.oscar.tagesplan.kueche.logik.Pantry.restockList
import java.time.LocalDate

/** Gericht: Zutaten und Kochzeit in Minuten. [id] nie ändern (Auswahl für den Abend). */
data class Dish(val id: String, val name: String, val ingredients: List<Ingredient>, val cookMinutes: Int)

/** Gericht für den Abend gilt nur für [day]; am nächsten Tag ist wieder keins gewählt. */
data class DinnerChoice(val dishId: String, val day: LocalDate)

/** Rezepte, Einkaufsliste und Hinweise. */
object Dishes {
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

    fun dinnerOn(choice: DinnerChoice?, dishes: List<Dish>, day: LocalDate): Dish? =
        choice?.takeIf { it.day == day }?.let { c -> dishes.firstOrNull { it.id == c.dishId } }

    fun dinnerHint(dish: Dish?): String? = dish?.let { "Heute: ${it.name} · ${it.cookMinutes} Min Kochzeit" }

    /** Einkaufs-Eintrag im Tagesplan (am Koch-Block), wenn Standardsachen knapp sind. */
    fun restockHint(restock: List<Ingredient>): String? =
        restock.takeIf { it.isNotEmpty() }?.let { "Einkaufen: " + it.joinToString(", ") { i -> i.name } }

    /** Hinweis am Koch-Block: Gericht für heute und Einkaufs-Eintrag, je eine Zeile. */
    fun kitchenHint(dish: Dish?, restock: List<Ingredient>): String? =
        listOfNotNull(dinnerHint(dish), restockHint(restock)).joinToString("\n").ifEmpty { null }

    fun newDishId(dishes: List<Dish>): String =
        generateSequence(1) { it + 1 }.map { "dish$it" }.first { id -> dishes.none { it.id == id } }
}

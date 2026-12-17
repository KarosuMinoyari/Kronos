/*
 * Sortierung von Rezepten und Vorrat.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.DishSort
import de.oscar.tagesplan.kueche.logik.Dishes.missingFor

/** Sortierung von Rezepten und Vorrat. */
object KitchenSorting {
    /**
     * Kochbereit = am wenigsten fehlt zuerst, Name = A–Z, Kochzeit = schnellste zuerst.
     *
     * @param dishes Rezepte
     * @param sort gewählte Sortierung
     * @param pantry Vorrat
     * @return sortierte Rezepte
     */
    fun sortDishes(dishes: List<Dish>, sort: DishSort, pantry: List<Ingredient>): List<Dish> = when (sort) {
        DishSort.Ready -> dishes.sortedBy { missingFor(it, pantry).size }
        DishSort.Name -> dishes.sortedBy { it.name.lowercase() }
        DishSort.CookTime -> dishes.sortedBy { it.cookMinutes }
    }

    /**
     * Vorrat immer A–Z, damit man eine Zutat schnell findet.
     *
     * @param pantry Vorrat
     * @return sortierter Vorrat
     */
    fun sortPantry(pantry: List<Ingredient>): List<Ingredient> = pantry.sortedBy { it.name.lowercase() }
}

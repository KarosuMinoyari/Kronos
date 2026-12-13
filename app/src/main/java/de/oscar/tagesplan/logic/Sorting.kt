package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.Quest
import de.oscar.tagesplan.data.TodoItem

/*
 * Sortierung der Listen. Alle Sortierungen sind stabil: Gleichrangiges bleibt in der eigenen Reihenfolge.
 * Die Auswahl wird gespeichert (ViewStore), die Listen selbst ändern sich dadurch nicht.
 */

enum class TodoSort(val label: String) { Own("Eigene"), Time("Tageszeit"), Open("Offen zuerst") }
enum class QuestSort(val label: String) { Standard("Standard"), Open("Offen zuerst"), Points("Punkte") }
enum class DishSort(val label: String) { Ready("Kochbereit"), Name("Name"), CookTime("Kochzeit") }

/** Eigene = gespeicherte Reihenfolge (per Griff), Tageszeit = nach Uhrzeit (ohne ans Ende), Offen zuerst = Erledigtes nach unten. */
fun sortTodos(items: List<TodoItem>, sort: TodoSort, done: (TodoItem) -> Boolean): List<TodoItem> = when (sort) {
    TodoSort.Own -> items
    TodoSort.Time -> legacyTodoOrder(items)
    TodoSort.Open -> items.sortedBy(done)
}

/** Standard = wie im Code, Offen zuerst = Erledigtes nach unten, Punkte = meiste zuerst. */
fun sortQuests(quests: List<Quest>, sort: QuestSort, done: Set<String>): List<Quest> = when (sort) {
    QuestSort.Standard -> quests
    QuestSort.Open -> quests.sortedBy { it.id in done }
    QuestSort.Points -> quests.sortedByDescending { it.points }
}

/** Kochbereit = am wenigsten fehlt zuerst, Name = A–Z, Kochzeit = schnellste zuerst. */
fun sortDishes(dishes: List<Dish>, sort: DishSort, pantry: List<Ingredient>): List<Dish> = when (sort) {
    DishSort.Ready -> dishes.sortedBy { missingFor(it, pantry).size }
    DishSort.Name -> dishes.sortedBy { it.name.lowercase() }
    DishSort.CookTime -> dishes.sortedBy { it.cookMinutes }
}

/** Vorrat immer A–Z, damit man eine Zutat schnell findet. */
fun sortPantry(pantry: List<Ingredient>): List<Ingredient> = pantry.sortedBy { it.name.lowercase() }

/** Gespeicherter Name → Wert; Unbekanntes (alte oder kaputte Einträge) → [default]. */
inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E = enumValues<E>().firstOrNull { it.name == name } ?: default

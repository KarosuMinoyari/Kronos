/*
 * Sortierung von To-dos und Quests.
 */
package de.oscar.tagesplan.quests.logik

import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.QuestSort
import de.oscar.tagesplan.global.logik.TodoRules.legacyTodoOrder
import de.oscar.tagesplan.global.logik.TodoSort

/** Sortierung von To-dos und Quests. */
object QuestSorting {
    /**
     * Eigene = gespeicherte Reihenfolge (per Griff), Tageszeit = nach Uhrzeit (ohne ans Ende), Offen zuerst = Erledigtes nach unten.
     *
     * @param items Einträge der To-do-Liste
     * @param sort gewählte Sortierung
     * @param done sagt, ob ein Eintrag erledigt ist
     * @return sortierte Einträge
     */
    fun sortTodos(items: List<TodoItem>, sort: TodoSort, done: (TodoItem) -> Boolean): List<TodoItem> = when (sort) {
        TodoSort.Own -> items
        TodoSort.Time -> legacyTodoOrder(items)
        TodoSort.Open -> items.sortedBy(done)
    }

    /**
     * Standard = wie im Code, Offen zuerst = Erledigtes nach unten, Punkte = meiste zuerst.
     *
     * @param quests Punktestand und erledigte Quests
     * @param sort gewählte Sortierung
     * @param done IDs der erledigten Quests
     * @return sortierte Quests
     */
    fun sortQuests(quests: List<Quest>, sort: QuestSort, done: Set<String>): List<Quest> = when (sort) {
        QuestSort.Standard -> quests
        QuestSort.Open -> quests.sortedBy { it.id in done }
        QuestSort.Points -> quests.sortedByDescending { it.points }
    }
}

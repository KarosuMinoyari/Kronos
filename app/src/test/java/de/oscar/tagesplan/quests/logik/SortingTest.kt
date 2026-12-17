/* Unit-Tests zu Sorting. */
package de.oscar.tagesplan.quests.logik

import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.DishSort
import de.oscar.tagesplan.global.logik.QuestSort
import de.oscar.tagesplan.global.logik.SortOrders.enumOr
import de.oscar.tagesplan.global.logik.TodoSort
import de.oscar.tagesplan.kueche.logik.Dish
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.KitchenSorting.sortDishes
import de.oscar.tagesplan.kueche.logik.KitchenSorting.sortPantry
import de.oscar.tagesplan.quests.logik.QuestSorting.sortQuests
import de.oscar.tagesplan.quests.logik.QuestSorting.sortTodos
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit-Tests zu Sorting; die Testnamen beschreiben den jeweiligen Fall. */
class SortingTest {
    private val late = TodoItem("late", "Abend", LocalTime.of(18, 30))
    private val none = TodoItem("none", "Ohne")
    private val early = TodoItem("early", "Früh", LocalTime.of(5, 45))
    private val todos = listOf(late, none, early)
    private fun List<TodoItem>.ids() = map { it.id }

    @Test
    fun todos_eigeneTageszeitOffen() {
        assertEquals(listOf("late", "none", "early"), sortTodos(todos, TodoSort.Own) { false }.ids())
        assertEquals(listOf("early", "late", "none"), sortTodos(todos, TodoSort.Time) { false }.ids())
        // Erledigtes nach unten, sonst eigene Reihenfolge
        assertEquals(listOf("none", "early", "late"), sortTodos(todos, TodoSort.Open) { it.id == "late" }.ids())
    }

    @Test
    fun quests_standardOffenPunkte() {
        val q = listOf(Quest("a", "A", 10), Quest("b", "B", 30), Quest("c", "C", 5))
        assertEquals(listOf("a", "b", "c"), sortQuests(q, QuestSort.Standard, setOf("a")).map { it.id })
        assertEquals(listOf("b", "c", "a"), sortQuests(q, QuestSort.Open, setOf("a")).map { it.id })
        assertEquals(listOf("b", "a", "c"), sortQuests(q, QuestSort.Points, emptySet()).map { it.id })
    }

    @Test
    fun quests_erledigtNachUnten_abgewaehltZurueckAnDenAltenPlatz() {
        val q = listOf(Quest("a", "A", 10), Quest("b", "B", 30), Quest("c", "C", 5))
        assertEquals(listOf("b", "c", "a"), sortQuests(q, QuestSort.Open, setOf("a")).map { it.id })
        assertEquals(listOf("c", "a", "b"), sortQuests(q, QuestSort.Open, setOf("a", "b")).map { it.id }) // Erledigte in Originalreihenfolge
        assertEquals(listOf("a", "c", "b"), sortQuests(q, QuestSort.Open, setOf("b")).map { it.id }) // „a“ abgewählt: wieder vorn
        assertEquals(q, sortQuests(q, QuestSort.Open, emptySet()))
    }

    @Test
    fun gerichte_kochbereitNameKochzeit() {
        val pasta = Dish("p", "pasta", listOf(Ingredient("Nudeln"), Ingredient("Tomaten")), 20)
        val omelett = Dish("o", "Omelett", listOf(Ingredient("Eier")), 10)
        val reis = Dish("r", "Reis", listOf(Ingredient("Reis")), 30)
        val pantry = listOf(Ingredient("Eier"), Ingredient("Nudeln"))
        val all = listOf(pasta, reis, omelett)
        assertEquals(listOf("o", "p", "r"), sortDishes(all, DishSort.Ready, pantry).map { it.id }) // 0, 1, 1 fehlen (stabil)
        assertEquals(listOf("o", "p", "r"), sortDishes(all, DishSort.Name, pantry).map { it.id })
        assertEquals(listOf("o", "p", "r"), sortDishes(all, DishSort.CookTime, pantry).map { it.id })    }

    @Test
    fun vorrat_aZ_ohneGrossKlein() {
        val p = listOf(Ingredient("milch"), Ingredient("Eier"), Ingredient("Butter"))
        assertEquals(listOf("Butter", "Eier", "milch"), sortPantry(p).map { it.name })
    }

    @Test
    fun gespeicherteWahl_unbekanntFaelltZurueck() {
        assertEquals(TodoSort.Time, enumOr("Time", TodoSort.Own))
        assertEquals(TodoSort.Own, enumOr("Kaputt", TodoSort.Own))
        assertEquals(QuestSort.Standard, enumOr(null, QuestSort.Standard))
    }
}

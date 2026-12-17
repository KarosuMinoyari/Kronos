/* Unit-Tests zu Reorder. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.DefaultTodos
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.PlanCodec.validatePlan
import de.oscar.tagesplan.global.logik.PlanEditing.moveBlock
import de.oscar.tagesplan.global.logik.TodoRules.decodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.encodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.legacyTodoOrder
import de.oscar.tagesplan.global.logik.TodoRules.moveTodo
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** Reihenfolge per Griff: To-do-Liste (Plätze) und Baukasten (Block hinter seinen Nachbarn ziehen). */
class ReorderTest {
    private val a = TodoItem("a", "A")
    private val b = TodoItem("b", "B", LocalTime.of(9, 0))
    private val c = TodoItem("c", "C", LocalTime.of(7, 0))
    private fun List<TodoItem>.ids() = joinToString("") { it.id }

    @Test
    fun todo_nachUntenUndOben() {
        assertEquals("bca", moveTodo(listOf(a, b, c), 0, 2).ids())
        assertEquals("cab", moveTodo(listOf(a, b, c), 2, 0).ids())
        assertEquals("bac", moveTodo(listOf(a, b, c), 0, 1).ids())
    }

    @Test
    fun todo_ungueltigeZieleWerdenBegrenzt_ungueltigeQuelleAendertNichts() {
        assertEquals("bca", moveTodo(listOf(a, b, c), 0, 99).ids())
        assertEquals("cab", moveTodo(listOf(a, b, c), 2, -5).ids())
        assertEquals("abc", moveTodo(listOf(a, b, c), 7, 0).ids())
        assertEquals("abc", moveTodo(listOf(a, b, c), 1, 1).ids())
        assertEquals("", moveTodo(emptyList(), 0, 0).ids())
    }

    @Test
    fun todo_reihenfolgeBleibtBeimSpeichernErhalten() {
        val moved = moveTodo(DefaultTodos, 2, 0)
        assertEquals(moved, decodeTodos(encodeTodos(moved)))
    }

    @Test
    fun todo_alteListenEinmaligNachUhrzeit_ohneUhrzeitAmEnde() {
        assertEquals("cba", legacyTodoOrder(listOf(a, b, c)).ids())
    }

    @Test
    fun plan_blockHinterNachbarnGezogen_aendertReihenfolge() {
        val plan = DefaultPlan.sortedBy { it.start }
        val nap = plan.indexOfFirst { it.title == "Nap" }
        // Nap ans Ende von Lernen (17:40): Mensa füllt die Lücke, Lernen bleibt 13:50, Nap danach, Kochen bleibt 18:00.
        val p = (moveBlock(plan, nap, 17 * 60 + 40) as EditResult.Ok).plan
        val titles = p.map { it.title }
        val i = titles.indexOf("Nap")
        assertEquals(listOf("Mensa", "Lernen", "Nap", "Kochen und Abendessen"), titles.subList(i - 2, i + 2))
        assertEquals(LocalTime.of(13, 50), p[i - 1].start)
        assertEquals(LocalTime.of(18, 0), p[i + 1].start)
        assertEquals(null, validatePlan(p))
    }
}

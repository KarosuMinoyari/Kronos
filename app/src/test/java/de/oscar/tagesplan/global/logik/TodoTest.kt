/* Unit-Tests zu Todo. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.BreakfastId
import de.oscar.tagesplan.global.daten.DefaultTodos
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.daten.TodoProof
import de.oscar.tagesplan.global.logik.TodoRules.breakfastDone
import de.oscar.tagesplan.global.logik.TodoRules.completeTodo
import de.oscar.tagesplan.global.logik.TodoRules.decodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.encodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.newTodoId
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Todo; die Testnamen beschreiben den jeweiligen Fall. */
class TodoTest {
    private val today = LocalDate.of(2026, 12, 14)
    private val breakfast = DefaultTodos.first { it.id == BreakfastId }

    @Test
    fun standard_mahlzeiten() {
        assertEquals(listOf("Frühstück", "Mittagessen", "Abendessen"), DefaultTodos.map { it.name })
    }

    @Test
    fun abhaken_ruecknahme_tageswechsel() {
        val s1 = completeTodo(QuestState(), breakfast, today)
        assertEquals(5, s1.points)
        assertTrue(breakfastDone(s1, today))
        val s2 = completeTodo(s1, breakfast, today)
        assertEquals(0, s2.points)
        assertFalse(breakfastDone(s2, today))
        assertFalse(breakfastDone(s1, today.plusDays(1))) // am nächsten Tag wieder offen
        assertEquals(10, completeTodo(s1, breakfast, today.plusDays(1)).points)
    }

    @Test
    fun fotoBeweis_nimmtNieZurueck() {
        val s1 = completeTodo(QuestState(), breakfast, today, TodoProof.Photo)
        assertEquals(s1, completeTodo(s1, breakfast, today, TodoProof.Photo))
    }

    @Test
    fun speicherformat_rundreise_und_neueId() {
        val items = DefaultTodos + TodoItem("todo1", "Vitamine", null, 2) + TodoItem("todo2", "Tab\tim Namen", LocalTime.of(8, 5), 99)
        val back = decodeTodos(encodeTodos(items))!!
        assertEquals(items.take(4), back.take(4))
        assertEquals(10, back[4].points) // auf 0–10 begrenzt
        assertEquals("Tab im Namen", back[4].name)
        assertEquals("todo3", newTodoId(items))
        assertEquals(null, decodeTodos("kaputt"))
    }
}

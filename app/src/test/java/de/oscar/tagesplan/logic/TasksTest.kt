package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.TodoItem
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalDate

class TasksTest {
    private val mon = LocalDate.of(2026, 12, 14)
    private fun task(plan: TaskPlan, level: TaskLevel = TaskLevel.Medium) = TodoItem("todo9", "Aufgabe", null, 0, level, plan)

    @Test fun dayTasksAreDueOnTheirDays() {
        assertTrue(task(TaskPlan.Daily).isDueOn(mon))
        val mwf = task(TaskPlan.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)))
        assertTrue(mwf.isDueOn(mon))
        assertFalse(mwf.isDueOn(mon.plusDays(1)))
        val once = task(TaskPlan.Once(mon.plusDays(3)))
        assertTrue(once.isDueOn(mon.plusDays(3)))
        assertFalse(once.isDueOn(mon))
        assertTrue(once.isOver(mon.plusDays(4)))
        assertFalse(task(TaskPlan.Span(mon, week = true)).isDueOn(mon))
    }

    @Test fun weekPeriodsRunMondayToSundayAndRepeat() {
        val week = task(TaskPlan.Span(mon.plusDays(2), week = true, target = 3))
        assertEquals(Period(mon, mon.plusDays(6)), week.periodOn(mon.plusDays(4)))
        assertNull(week.periodOn(mon.plusDays(7))) // ohne Wiederholung vorbei
        assertTrue(week.isOver(mon.plusDays(7)))
        assertNull(week.periodOn(mon.minusDays(1)))
        val repeating = task(TaskPlan.Span(mon, week = true, repeat = true))
        assertEquals(Period(mon.plusDays(14), mon.plusDays(20)), repeating.periodOn(mon.plusDays(16)))
        assertFalse(repeating.isOver(mon.plusDays(100)))
    }

    @Test fun dayPeriodsStopAtTheSeasonEnd() {
        // Saison 13 endet So 03.01.2027: 10 Tage ab 30.12. werden gekürzt, die Wiederholung beginnt mit der neuen Saison.
        val start = LocalDate.of(2026, 12, 30)
        val t = task(TaskPlan.Span(start, week = false, days = 10, repeat = true))
        assertEquals(Period(start, LocalDate.of(2027, 1, 3)), t.periodOn(start))
        assertEquals(Period(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 13)), t.periodOn(LocalDate.of(2027, 1, 5)))
        assertEquals(4, t.periodOn(start)!!.daysLeft(LocalDate.of(2027, 1, 1)) + 1)
    }

    @Test fun questsAndXp() {
        val t = task(TaskPlan.Daily, TaskLevel.Hard)
        assertEquals(20, todoQuest(t).points)
        assertEquals(XpKind.Own, todoQuest(t).kind)
        val breakfast = de.oscar.tagesplan.data.DefaultTodos.first()
        assertEquals(XpKind.Auto, todoQuest(breakfast).kind)
        assertEquals(5, todoQuest(breakfast).points)
        val l = task(TaskPlan.Span(mon, week = true), TaskLevel.Hard)
        val q = longQuest(l, l.periodOn(mon)!!)
        assertEquals(60, q.points)
        assertEquals("long:todo9@2026-12-14", q.id)
        assertEquals(XpKind.Long, q.kind)
    }

    @Test fun storageRoundTripAndOldLines() {
        val items = listOf(
            task(TaskPlan.Daily),
            task(TaskPlan.Weekdays(setOf(DayOfWeek.TUESDAY, DayOfWeek.SUNDAY)), TaskLevel.Hard).copy(id = "todo2"),
            task(TaskPlan.Once(mon), TaskLevel.Easy).copy(id = "todo3"),
            task(TaskPlan.Span(mon, week = false, days = 10, target = 4, repeat = true)).copy(id = "todo4"),
        )
        assertEquals(items, decodeTodos(encodeTodos(items)))
        // Zeile von vor 1.46.0 (ID, Uhrzeit, Punkte, Name): Leicht und täglich.
        assertEquals(TodoItem("todo1", "Vitamine", null, 2, TaskLevel.Easy, TaskPlan.Daily), decodeTodos("todo1\t\t2\tVitamine")!!.single())
        assertEquals("Di, So", planLabel(TaskPlan.Weekdays(setOf(DayOfWeek.SUNDAY, DayOfWeek.TUESDAY))))
        assertEquals("10 Tage · 4× · wiederholt", planLabel(TaskPlan.Span(mon, false, 10, 4, true)))
    }

    @Test
    fun editorDatesParse() {
        val today = LocalDate.of(2026, 12, 16)
        assertEquals(LocalDate.of(2026, 12, 17), parseTaskDate("17.12.2026", today))
        assertEquals(LocalDate.of(2026, 12, 17), parseTaskDate("17.12.", today))
        assertEquals(LocalDate.of(2027, 1, 3), parseTaskDate("3.1.", today)) // schon vorbei → nächstes Jahr
        assertEquals(LocalDate.of(2027, 1, 3), parseTaskDate("03.01.27", today))
        assertEquals(LocalDate.of(2026, 12, 17), parseTaskDate("2026-12-17", today))
        assertNull(parseTaskDate("31.02.2026", today))
        assertNull(parseTaskDate("morgen", today))
        assertEquals("17.12.2026", formatTaskDate(LocalDate.of(2026, 12, 17)))
    }
}

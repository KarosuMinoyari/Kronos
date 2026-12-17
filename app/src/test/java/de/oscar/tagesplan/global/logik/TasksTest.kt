/* Unit-Tests zu Tasks. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.TaskRules.stepLong
import de.oscar.tagesplan.global.daten.DefaultTodos
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.TaskRules.formatTaskDate
import de.oscar.tagesplan.global.logik.TaskRules.isDueOn
import de.oscar.tagesplan.global.logik.TaskRules.isOver
import de.oscar.tagesplan.global.logik.TaskRules.longQuest
import de.oscar.tagesplan.global.logik.TaskRules.parseTaskDate
import de.oscar.tagesplan.global.logik.TaskRules.periodOn
import de.oscar.tagesplan.global.logik.TaskRules.planLabel
import de.oscar.tagesplan.global.logik.TodoRules.decodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.encodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.todoQuest
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Tasks; die Testnamen beschreiben den jeweiligen Fall. */
class TasksTest {
    private val mon = LocalDate.of(2026, 12, 14)
    private fun task(plan: TaskPlan, level: TaskLevel = TaskLevel.Medium) = TodoItem("todo9", "Aufgabe", null, 0, level, plan)

    @Test fun dayTasksAreDueOnTheirDays() {
        assertTrue(isDueOn(task(TaskPlan.Daily), mon))
        val mwf = task(TaskPlan.Weekdays(setOf(DayOfWeek.MONDAY, DayOfWeek.FRIDAY)))
        assertTrue(isDueOn(mwf, mon))
        assertFalse(isDueOn(mwf, mon.plusDays(1)))
        val once = task(TaskPlan.Once(mon.plusDays(3)))
        assertTrue(isDueOn(once, mon.plusDays(3)))
        assertFalse(isDueOn(once, mon))
        assertTrue(isOver(once, mon.plusDays(4)))
        assertFalse(isDueOn(task(TaskPlan.Span(mon, week = true)), mon))
    }

    @Test fun weekPeriodsRunMondayToSundayAndRepeat() {
        val week = task(TaskPlan.Span(mon.plusDays(2), week = true, target = 3))
        assertEquals(Period(mon, mon.plusDays(6)), periodOn(week, mon.plusDays(4)))
        assertNull(periodOn(week, mon.plusDays(7))) // ohne Wiederholung vorbei
        assertTrue(isOver(week, mon.plusDays(7)))
        assertNull(periodOn(week, mon.minusDays(1)))
        val repeating = task(TaskPlan.Span(mon, week = true, repeat = true))
        assertEquals(Period(mon.plusDays(14), mon.plusDays(20)), periodOn(repeating, mon.plusDays(16)))
        assertFalse(isOver(repeating, mon.plusDays(100)))
    }

    @Test fun dayPeriodsStopAtTheSeasonEnd() {
        // Saison 13 endet So 03.01.2027: 10 Tage ab 30.12. werden gekürzt, die Wiederholung beginnt mit der neuen Saison.
        val start = LocalDate.of(2026, 12, 30)
        val t = task(TaskPlan.Span(start, week = false, days = 10, repeat = true))
        assertEquals(Period(start, LocalDate.of(2027, 1, 3)), periodOn(t, start))
        assertEquals(Period(LocalDate.of(2027, 1, 4), LocalDate.of(2027, 1, 13)), periodOn(t, LocalDate.of(2027, 1, 5)))
        assertEquals(4, periodOn(t, start)!!.daysLeft(LocalDate.of(2027, 1, 1)) + 1)
    }

    @Test fun questsAndXp() {
        val t = task(TaskPlan.Daily, TaskLevel.Hard)
        assertEquals(20, todoQuest(t).points)
        assertEquals(XpKind.Own, todoQuest(t).kind)
        val breakfast = de.oscar.tagesplan.global.daten.DefaultTodos.first()
        assertEquals(XpKind.Auto, todoQuest(breakfast).kind)
        assertEquals(5, todoQuest(breakfast).points)
        val l = task(TaskPlan.Span(mon, week = true), TaskLevel.Hard)
        val q = longQuest(l, periodOn(l, mon)!!)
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
    fun longTaskPaysOnTheLastStepAndTakesItBack() {
        val item = task(TaskPlan.Span(mon, week = true, target = 2), TaskLevel.Hard)
        val one = stepLong(item, 1, QuestState(), emptyMap(), mon)!!
        assertEquals(0, one.quests.points)
        val two = stepLong(item, 1, one.quests, one.progress, mon.plusDays(1))!!
        assertEquals(60, two.quests.points)
        assertNull(stepLong(item, 1, two.quests, two.progress, mon.plusDays(1)))
        val back = stepLong(item, -1, two.quests, two.progress, mon.plusDays(2))!!
        assertEquals(0, back.quests.points)
        assertEquals(0, back.quests.xp)
        assertNull(stepLong(item, 1, back.quests, back.progress, mon.plusDays(7))) // Zeitraum vorbei
    }

    @Test
    fun completionFromBeforeTheXpSystemRefundsTheOldPoints() {
        // Vor dem Update abgehakt: kein Protokoll, also genau die damaligen Punkte zurück und keine XP.
        val old = TodoItem("todo1", "Vitamine", null, 3)
        val state = QuestState(points = 3, day = mon, done = setOf("todo:todo1"))
        val back = state.toggle(todoQuest(old), mon)
        assertEquals(0, back.points)
        assertEquals(0, back.xp)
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

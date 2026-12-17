/* Unit-Tests zu TaskImport. */
package de.oscar.tagesplan.tagesplan.logik

import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.IMPORTED_TASK_PREFIX
import de.oscar.tagesplan.global.logik.TaskImport
import de.oscar.tagesplan.global.logik.TaskImportRules.mergeTasks
import de.oscar.tagesplan.global.logik.TaskImportRules.parseTaskImport
import de.oscar.tagesplan.global.logik.TaskImportRules.taskSummary
import de.oscar.tagesplan.global.logik.TaskLevel
import de.oscar.tagesplan.global.logik.TaskMerge
import de.oscar.tagesplan.global.logik.TaskPlan
import de.oscar.tagesplan.global.logik.TaskRules.isDueOn
import de.oscar.tagesplan.global.logik.TaskRules.isOver
import de.oscar.tagesplan.global.logik.TaskRules.taskLabel
import de.oscar.tagesplan.global.logik.TaskRules.windowLabel
import de.oscar.tagesplan.global.logik.TodoRules.decodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.encodeTodos
import de.oscar.tagesplan.global.logik.WeekImport
import de.oscar.tagesplan.global.logik.WeekPlan
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import de.oscar.tagesplan.tagesplan.logik.ShareImport.detectImport
import de.oscar.tagesplan.tagesplan.logik.ShareImport.importText
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu TaskImport; die Testnamen beschreiben den jeweiligen Fall. */
class TaskImportTest {
    private fun d(s: String) = LocalDate.parse(s)
    private fun file(tasks: String, extra: String = "") = """{"version":3$extra,"aufgaben":[$tasks]}"""
    private fun ok(tasks: String) = (parseTaskImport(file(tasks)) as? TaskImport.Ok)?.items
        ?: error((parseTaskImport(file(tasks)) as TaskImport.Error).message)
    private fun err(tasks: String) = (parseTaskImport(file(tasks)) as TaskImport.Error).message

    @Test fun readsAllKinds() {
        val items = ok(
            """
            {"titel":"Wäsche zusammenlegen","wann":"einmal","datum":"2026-12-16"},
            {"titel":"2 h Lernen","stufe":"schwer","von":"2026-12-19","bis":"2027-02-12","ausser":["2027-01-01"]},
            {"titel":"2 h Lernen (Wochenende)","wann":"wochentage","tage":["sa","so"],"von":"16.01.2027","bis":"2027-02-07","stufe":"Schwer"},
            {"titel":"Miete überweisen","wann":"länger","von":"2026-12-22","dauer":10,"uhrzeit":"18:00"},
            {"titel":"Gym","wann":"laenger","von":"2026-12-21","woche":true,"anzahl":3,"wiederholen":true}
            """,
        )
        assertEquals(5, items.size)
        assertEquals(TaskPlan.Once(d("2026-12-16")), items[0].plan)
        assertEquals(TaskLevel.Easy, items[0].level)
        assertEquals(TaskPlan.Daily, items[1].plan)
        assertEquals(TaskLevel.Hard, items[1].level)
        assertEquals(d("2026-12-19") to d("2027-02-12"), items[1].from to items[1].to)
        assertEquals(setOf(d("2027-01-01")), items[1].skip)
        assertEquals(TaskPlan.Weekdays(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)), items[2].plan)
        assertEquals(d("2027-01-16"), items[2].from)
        assertEquals(TaskPlan.Span(d("2026-12-22"), false, 10, 1, false), items[3].plan)
        assertEquals(LocalTime.of(18, 0), items[3].time)
        assertNull(items[3].from) // Zeitraum nur bei täglich/Wochentagen
        assertEquals(TaskPlan.Span(d("2026-12-21"), true, 7, 3, true), items[4].plan)
        assertTrue(items.all { it.id.startsWith(IMPORTED_TASK_PREFIX) && !it.isMeal })
    }

    @Test fun idsAreStableAndDistinct() {
        val a = ok("""{"titel":"Miete überweisen","wann":"laenger","von":"2026-12-22","dauer":10},{"titel":"Miete überweisen","wann":"laenger","von":"2027-01-22","dauer":10}""")
        assertEquals("imp-miete-ueberweisen-2026-12-22", a[0].id)
        assertEquals("imp-miete-ueberweisen-2027-01-22", a[1].id)
        assertEquals(a, ok("""{"titel":"Miete überweisen","wann":"laenger","von":"2026-12-22","dauer":10},{"titel":"Miete überweisen","wann":"laenger","von":"2027-01-22","dauer":10}"""))
        assertEquals("imp-wb-1", ok("""{"id":"WB-1","titel":"X"}""")[0].id)
        assertTrue(err("""{"titel":"X"},{"titel":"X"}""").contains("„id“"))
    }

    @Test fun clearErrors() {
        assertTrue(err("""{"titel":""}""").contains("Aufgabe 1: „titel“ fehlt"))
        assertTrue(err("""{"titel":"A","farbe":"red"}""").contains("unbekanntes Feld „farbe“"))
        assertTrue(err("""{"titel":"A","stufe":"extrem"}""").contains("Erlaubt: leicht, mittel, schwer"))
        assertTrue(err("""{"titel":"A","wann":"einmal"}""").contains("„datum“ fehlt"))
        assertTrue(err("""{"titel":"A","wann":"wochentage"}""").contains("„tage“ fehlt"))
        assertTrue(err("""{"titel":"A","wann":"wochentage","tage":["xy"]}""").contains("Tag „xy“ unbekannt"))
        assertTrue(err("""{"titel":"A","wann":"laenger","von":"2026-12-22","dauer":40}""").contains("zwischen 1 und 28"))
        assertTrue(err("""{"titel":"A","wann":"laenger","dauer":4}""").contains("„von“ fehlt"))
        assertTrue(err("""{"titel":"A","von":"2027-01-02","bis":"2027-01-01"}""").contains("„bis“ liegt vor „von“"))
        assertTrue(err("""{"titel":"A","wann":"einmal","datum":"2026-12-16","ausser":[]}""").contains("passt nicht"))
        assertTrue(err("""{"titel":"A","uhrzeit":"8 Uhr"}""").contains("„uhrzeit“"))
        assertTrue(err("""{"titel":"A","wann":"irgendwann"}""").contains("Erlaubt: einmal, taeglich, wochentage, laenger"))
        assertTrue((parseTaskImport("""{"version":2,"aufgaben":[]}""") as TaskImport.Error).message.contains("Version 3"))
        assertNull(parseTaskImport("""{"version":3,"daten":{}}"""))
    }

    @Test fun windowAndSkipDecideWhenDue() {
        val t = ok("""{"titel":"Lernen","von":"2026-12-19","bis":"2027-02-12","ausser":["2027-01-01"]}""")[0]
        assertFalse(isDueOn(t, d("2026-12-18")))
        assertTrue(isDueOn(t, d("2026-12-19")))
        assertFalse(isDueOn(t, d("2027-01-01")))
        assertTrue(isDueOn(t, d("2027-02-12")))
        assertFalse(isDueOn(t, d("2027-02-13")))
        assertFalse(isOver(t, d("2027-02-12")))
        assertTrue(isOver(t, d("2027-02-13")))
        val w = ok("""{"titel":"WE","wann":"wochentage","tage":["sa"],"von":"2027-01-16"}""")[0]
        assertFalse(isDueOn(w, d("2027-01-09"))) // Samstag vor dem Beginn
        assertTrue(isDueOn(w, d("2027-01-16")))
        assertFalse(isDueOn(w, d("2027-01-17")))
        assertEquals("täglich · 19.12.–12.02. · ohne 01.01.", taskLabel(t))
        assertEquals("Sa · ab 16.01.", taskLabel(w))
        assertNull(windowLabel(TodoItem("x", "X")))
        val rent = ok("""{"titel":"Miete","wann":"laenger","von":"2026-12-22","dauer":10}""")[0]
        assertEquals("10 Tage · ab 22.12.", taskLabel(rent))
    }

    @Test fun storageKeepsWindowAndReadsOldLines() {
        val items = ok("""{"titel":"Lernen","von":"2026-12-19","bis":"2027-02-12","ausser":["2027-01-01","2026-12-24"]}""") + TodoItem("todo1", "Alt")
        assertEquals(items, decodeTodos(encodeTodos(items)))
        val old = decodeTodos("todo1\t\t0\tAlt\tm\tw67")!!.single()
        assertEquals(TaskPlan.Weekdays(setOf(DayOfWeek.SATURDAY, DayOfWeek.SUNDAY)), old.plan)
        assertNull(old.from)
        assertTrue(old.skip.isEmpty())
    }

    @Test fun mergeReplacesSameIdAndAppendsNew() {
        val mine = TodoItem("todo1", "Eigene")
        val v1 = ok("""{"titel":"A","wann":"einmal","datum":"2026-12-17"},{"titel":"B"}""")
        val (first, m1) = mergeTasks(listOf(mine), v1)
        assertEquals(TaskMerge(2, 0), m1)
        assertEquals(listOf("todo1") + v1.map { it.id }, first.map { it.id })
        val v2 = ok("""{"titel":"B","stufe":"schwer"},{"titel":"C"}""")
        val (second, m2) = mergeTasks(first, v2)
        assertEquals(TaskMerge(1, 1), m2)
        assertEquals(4, second.size)
        assertEquals(TaskLevel.Hard, second.first { it.name == "B" }.level)
        assertEquals("11 Aufgaben übernommen (3 neu, 8 aktualisiert).", taskSummary(TaskMerge(3, 8)))
        assertEquals("1 Aufgabe übernommen.", taskSummary(TaskMerge(1, 0)))
    }

    @Test fun oneFileBringsPlanAndTasks() {
        var week: String? = null
        var tasks: List<TodoItem>? = null
        val both = file("""{"titel":"Koffer packen","wann":"einmal","datum":"2026-12-20"}""", ""","daten":{"2026-12-17":[]}""")
        val n = importText(both, false, { parseWeekPlan(it).also { r -> if (r is WeekImport.Ok) week = it } }, { tasks = it; TaskMerge(it.size, 0) })
        assertFalse(n.text, n.error)
        assertEquals("1 Datum übernommen. Wochentage unverändert. 1 Aufgabe übernommen.", n.text)
        assertEquals(both, week)
        assertEquals("Koffer packen", tasks!!.single().name)
        assertEquals(ImportKind.WeekPlan, detectImport(file("""{"titel":"A"}""")))
    }

    @Test fun onlyTasksLeavesWeekAlone() {
        var weekCalled = false
        val n = importText(file("""{"titel":"A"}"""), true, { weekCalled = true; parseWeekPlan(it) }, { TaskMerge(it.size, 0) })
        assertFalse(n.error)
        assertEquals("1 Aufgabe übernommen.", n.text)
        assertFalse(weekCalled)
    }

    @Test fun anyErrorChangesNothing() {
        var week: String? = null
        var tasks: List<TodoItem>? = null
        val badTasks = file("""{"titel":"A","stufe":"extrem"}""", ""","daten":{"2026-12-17":[]}""")
        assertTrue(importText(badTasks, false, { week = it; parseWeekPlan(it) }, { tasks = it; TaskMerge(0, 0) }).error)
        val badWeek = file("""{"titel":"A"}""", ""","daten":{"2026-12-17":[{"von":"9:00","bis":"8:00","typ":"uni"}]}""")
        assertTrue(importText(badWeek, false, { parseWeekPlan(it) }, { tasks = it; TaskMerge(0, 0) }).error)
        assertNull(week)
        assertNull(tasks)
    }
}

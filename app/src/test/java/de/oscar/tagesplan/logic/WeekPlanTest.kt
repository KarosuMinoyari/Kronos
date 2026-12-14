package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.PlanBlock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.DayOfWeek
import java.time.LocalTime

class WeekPlanTest {
    private val sample = """{"version":1,"wochenplan":{"mo":[{"von":"10:00","bis":"11:30","titel":"Termin B","ort":"Raum 1","typ":"kurs"},
        {"von":"08:00","bis":"09:00","titel":"Termin A","typ":"termin"}],"di":[],"mi":[],"do":[],"fr":[],"sa":[],"so":[]}}"""

    private fun ok(json: String) = (parseWeekPlan(json) as WeekImport.Ok).week
    private fun error(json: String) = (parseWeekPlan(json) as WeekImport.Error).message

    @Test fun readsDaysSortedAndEmptyDays() {
        val week = ok(sample)
        assertEquals(listOf("Termin A", "Termin B"), week.getValue(DayOfWeek.MONDAY).map { it.title })
        assertEquals(WeekEntry(600, 690, "Termin B", "Raum 1", "kurs"), week.getValue(DayOfWeek.MONDAY)[1])
        assertTrue(week.getValue(DayOfWeek.SUNDAY).isEmpty())
        assertEquals(7, week.size)
    }

    @Test fun missingDayIsEmptyAndMidnightEndAllowed() {
        val week = ok("""{"version":1,"wochenplan":{"fr":[{"von":"23:00","bis":"24:00","titel":"Spät"}]}}""")
        assertEquals(1440, week.getValue(DayOfWeek.FRIDAY).single().toMin)
        assertTrue(week.getValue(DayOfWeek.MONDAY).isEmpty())
    }

    @Test fun clearErrors() {
        assertTrue(error("").contains("leer"))
        assertTrue(error("not json").contains("JSON"))
        assertTrue(error("""{"version":2,"wochenplan":{}}""").contains("Version"))
        assertTrue(error("""{"version":1}""").contains("wochenplan"))
        assertTrue(error("""{"version":1,"wochenplan":{"xx":[]}}""").contains("xx"))
        assertTrue(error("""{"version":1,"wochenplan":{"mo":{}}}""").contains("Montag"))
        assertTrue(error("""{"version":1,"wochenplan":{"di":[{"von":"9","bis":"10:00","titel":"X"}]}}""").startsWith("Dienstag, Eintrag 1"))
        assertTrue(error("""{"version":1,"wochenplan":{"mo":[{"von":"10:00","bis":"09:00","titel":"X"}]}}""").contains("nach"))
        assertTrue(error("""{"version":1,"wochenplan":{"mo":[{"von":"08:00","bis":"09:00","titel":" "}]}}""").contains("titel"))
        assertTrue(error("""{"version":1,"wochenplan":{"mo":[{"von":"08:00","bis":"09:00","titel":"X","ort":5}]}}""").contains("ort"))
        assertTrue(
            error("""{"version":1,"wochenplan":{"mo":[{"von":"08:00","bis":"09:30","titel":"A"},{"von":"09:00","bis":"10:00","titel":"B"}]}}""")
                .contains("überschneidet"),
        )
    }

    private val base = listOf(
        PlanBlock("Schlafen", LocalTime.of(22, 0), points = 30),
        PlanBlock("Frei", LocalTime.of(7, 0)),
        PlanBlock("Lernen", LocalTime.of(14, 0), points = 20),
    )

    @Test fun emptyDayKeepsBase() {
        assertSame(base, planForDay(base, emptyList()))
    }

    @Test fun entriesOverlayAndBaseResumes() {
        val day = planForDay(base, ok(sample).getValue(DayOfWeek.MONDAY))
        assertEquals(
            listOf("07:00 Frei", "08:00 Termin A", "09:00 Frei", "10:00 Termin B", "11:30 Frei", "14:00 Lernen", "22:00 Schlafen"),
            day.map { formatClock(it.start) + " " + it.title },
        )
        assertEquals("Raum 1 · kurs", day[3].hint)
        assertEquals(null, validatePlan(day))
    }

    @Test fun coveredStartMovesBlockAndKeepsPointsOnce() {
        // Lernen beginnt um 14:00 im Termin: es geht danach weiter und behält seine Punkte (nur einmal sichtbar).
        val day = planForDay(base, listOf(WeekEntry(13 * 60, 15 * 60, "Kurs")))
        assertEquals(listOf("07:00", "13:00", "15:00", "22:00"), day.map { formatClock(it.start) })
        assertEquals(20, day[2].points)
        // Lernen schon vorher sichtbar: die Fortsetzung bringt keine Punkte.
        val split = planForDay(base, listOf(WeekEntry(15 * 60, 16 * 60, "Kurs")))
        assertEquals(listOf(20, 0), split.filter { it.title == "Lernen" }.map { it.points })
    }

    @Test fun entryUntilMidnightResumesSleep() {
        val day = planForDay(base, listOf(WeekEntry(23 * 60, 1440, "Spät")))
        assertEquals(listOf("00:00 Schlafen", "07:00 Frei", "14:00 Lernen", "22:00 Schlafen", "23:00 Spät"), day.map { formatClock(it.start) + " " + it.title })
        assertEquals(null, validatePlan(day))
    }

    @Test fun sameTypeSameColor() {
        val day = planForDay(base, listOf(WeekEntry(8 * 60, 9 * 60, "A", type = "Kurs"), WeekEntry(10 * 60, 11 * 60, "B", type = "kurs")))
        assertEquals(day.first { it.title == "A" }.color, day.first { it.title == "B" }.color)
    }
}

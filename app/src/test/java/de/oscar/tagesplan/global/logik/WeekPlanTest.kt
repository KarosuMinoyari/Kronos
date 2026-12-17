/* Unit-Tests zu WeekPlan. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.validatePlan
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import de.oscar.tagesplan.global.logik.WeekRules.planFor
import de.oscar.tagesplan.global.logik.WeekRules.planForDay
import de.oscar.tagesplan.global.ui.theme.BlockColors
import java.time.DayOfWeek
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu WeekPlan; die Testnamen beschreiben den jeweiligen Fall. */
class WeekPlanTest {
    private val sample = """{"version":1,"wochenplan":{"mo":[{"von":"10:00","bis":"11:30","titel":"Termin B","ort":"Raum 1","typ":"kurs"},
        {"von":"08:00","bis":"09:00","titel":"Termin A","typ":"termin"}],"di":[],"mi":[],"do":[],"fr":[],"sa":[],"so":[]}}"""

    private fun ok(json: String) = (parseWeekPlan(json) as WeekImport.Ok).week
    private fun error(json: String) = (parseWeekPlan(json) as WeekImport.Error).message

    @Test fun readsDaysSortedAndEmptyDays() {
        val week = ok(sample)
        assertEquals(listOf("Termin A", "Termin B"), week.days.getValue(DayOfWeek.MONDAY).entries.map { it.title })
        assertEquals(WeekEntry(600, 690, "Termin B", "Raum 1", "kurs"), week.days.getValue(DayOfWeek.MONDAY).entries[1])
        assertTrue(week.days.getValue(DayOfWeek.SUNDAY).entries.isEmpty())
        assertEquals(7, week.days.size)
    }

    @Test fun missingDayIsEmptyAndMidnightEndAllowed() {
        val week = ok("""{"version":1,"wochenplan":{"fr":[{"von":"23:00","bis":"24:00","titel":"Spät"}]}}""")
        assertEquals(1440, week.days.getValue(DayOfWeek.FRIDAY).entries.single().toMin)
        assertTrue(week.days.getValue(DayOfWeek.MONDAY).entries.isEmpty())
    }

    @Test fun clearErrors() {
        assertTrue(error("").contains("leer"))
        assertTrue(error("not json").contains("JSON"))
        assertTrue(error("""{"version":4,"wochenplan":{}}""").contains("Version"))
        assertTrue(error("""{"version":1}""").contains("wochenplan"))
        assertTrue(error("""{"version":1,"wochenplan":{"xx":[]}}""").contains("xx"))
        assertTrue(error("""{"version":1,"wochenplan":{"mo":5}}""").contains("Montag"))
        assertTrue(error("""{"version":1,"wochenplan":{"di":[{"von":"9","bis":"10:00","titel":"X"}]}}""").startsWith("Dienstag, Termin 1"))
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
        val day = planForDay(base, ok(sample).days.getValue(DayOfWeek.MONDAY).entries)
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


    private val v2 = """{"version":2,"wochenplan":{
        "mo":{"vorlage":[
            {"start":"07:00","titel":"Aufstehen","farbe":"coral"},
            {"start":"08:00","titel":"Lernen","hinweis":"Wiederholen","punkte":15},
            {"start":"23:00","titel":"Schlafen"}],
          "termine":[
            {"von":"09:00","bis":"10:30","titel":"Vorlesung A","ort":"HS 1","typ":"uni"},
            {"von":"10:30","bis":"10:45","typ":"pause"},
            {"von":"10:45","bis":"12:15","titel":"Vorlesung B","typ":"uni"},
            {"von":"12:15","bis":"13:00","typ":"mensa"}]},
        "di":[{"von":"16:00","bis":"17:00","titel":"Nachhilfe Mathe","typ":"nachhilfe"}]}}"""

    @Test fun templateReplacesDayPlanAndEntriesAreInserted() {
        val week = ok(v2)
        val day = week.planFor(base, dateOf(DayOfWeek.MONDAY))
        assertEquals(
            listOf("07:00 Aufstehen", "08:00 Lernen", "09:00 Vorlesung A", "10:30 Pause", "10:45 Vorlesung B", "12:15 Mensa", "13:00 Lernen", "23:00 Schlafen"),
            day.map { formatClock(it.start) + " " + it.title },
        )
        assertEquals(null, validatePlan(day))
        // Struktur wie im Tagesplan: Farbe nach Name, Punkte angegeben oder Standard nach Name.
        assertEquals(BlockColors.Coral, day[0].color)
        assertEquals(20, day[0].points)
        assertEquals(15, day[1].points)
        assertEquals(0, day[6].points) // Fortsetzung von Lernen: keine doppelten Punkte
        assertEquals("Wiederholen", day[1].hint)
    }

    @Test fun eachTypeHasItsOwnLook() {
        val day = ok(v2).planFor(base, dateOf(DayOfWeek.MONDAY))
        val uni = day.first { it.title == "Vorlesung A" }
        val pause = day.first { it.title == "Pause" }
        val mensa = day.first { it.title == "Mensa" }
        val tutoring = ok(v2).planFor(base, dateOf(DayOfWeek.TUESDAY)).first { it.title == "Nachhilfe Mathe" }
        assertEquals(WeekType.Uni.color, uni.color)
        assertEquals("HS 1 · Uni", uni.hint)
        assertEquals(WeekType.Pause.color, pause.color)
        assertEquals(null, pause.hint) // Titel ist schon „Pause“
        assertEquals(WeekType.Mensa.color, mensa.color)
        assertEquals(WeekType.Nachhilfe.color, tutoring.color)
        assertEquals(4, WeekType.entries.map { it.color }.toSet().size)
    }

    @Test fun withoutTemplateOldBehaviour() {
        val week = ok(v2)
        assertEquals(null, week.days.getValue(DayOfWeek.TUESDAY).template)
        // Dienstag: normaler Tagesplan plus Termin.
        assertEquals(listOf("07:00", "14:00", "16:00", "17:00", "22:00"), week.planFor(base, dateOf(DayOfWeek.TUESDAY)).map { formatClock(it.start) })
        // Leerer Tag und kein Wochenplan: normaler Tagesplan.
        assertSame(base, week.planFor(base, dateOf(DayOfWeek.SUNDAY)))
        assertSame(base, (null as WeekPlan?).planFor(base, dateOf(DayOfWeek.MONDAY)))
    }

    @Test fun version2Errors() {
        assertTrue(error("""{"version":2,"wochenplan":{"mo":[{"von":"08:00","bis":"09:00","titel":"X","typ":"termin"}]}}""").contains("Erlaubt: uni, pause, mensa, nachhilfe"))
        assertTrue(error("""{"version":2,"wochenplan":{"mo":[{"von":"08:00","bis":"09:00","titel":"X"}]}}""").contains("typ"))
        assertTrue(error("""{"version":2,"wochenplan":{"mo":{"vorlage":[]}}}""").contains("Vorlage"))
        assertTrue(error("""{"version":2,"wochenplan":{"mo":{"vorlage":[{"start":"07:00","titel":"A"},{"start":"07:00","titel":"B"}]}}}""").contains("selben Zeit"))
        assertTrue(error("""{"version":2,"wochenplan":{"mo":{"vorlage":[{"start":"07:00","titel":"A","farbe":"beige"}]}}}""").contains("Farbe"))
        assertTrue(error("""{"version":2,"wochenplan":{"mo":{"vorlage":[{"start":"07:00","titel":"A","punkte":"viel"}]}}}""").contains("punkte"))
        assertTrue(error("""{"version":2,"wochenplan":{"mo":{"vorlage":[{"titel":"A"}]}}}""").startsWith("Montag, Vorlage-Block 1"))
        assertTrue(error("""{"version":2,"wochenplan":{"mo":{"termine":[],"extra":1}}}""").contains("extra"))
        assertTrue(error("""{"version":2,"wochenplan":{"mo":{"vorlage":{}}}}""").contains("vorlage"))
    }
}

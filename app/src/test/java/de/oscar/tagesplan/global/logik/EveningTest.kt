/* Unit-Tests zu Evening. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import de.oscar.tagesplan.global.logik.WeekRules.nextBlockAlarm
import de.oscar.tagesplan.global.logik.WeekRules.nextEveningAsk
import de.oscar.tagesplan.global.logik.WeekRules.openEvening
import de.oscar.tagesplan.global.logik.WeekRules.planFor
import de.oscar.tagesplan.global.logik.WeekRules.variantLabel
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Evening; die Testnamen beschreiben den jeweiligen Fall. */
class EveningTest {
    private fun ok(json: String) = (parseWeekPlan(json) as WeekImport.Ok).week
    private fun error(json: String) = (parseWeekPlan(json) as WeekImport.Error).message
    private fun mo(day: String) = """{"version":2,"wochenplan":{"mo":$day}}"""

    private val abend = """"abend":{"ab":"19:00","standard":"zuhause","varianten":{
        "zuhause":[{"start":"19:00","titel":"Kochen"},{"start":"20:00","titel":"Frei"},{"start":"22:00","titel":"Schlafen","wecker":true}],
        "mensa":[{"start":"19:00","titel":"Weg zur Mensa"},{"start":"19:30","titel":"Mensa"},{"start":"21:00","titel":"Schlafen"}]}}"""
    private val week = ok(mo("""{"vorlage":[{"start":"06:00","titel":"Aufstehen"},{"start":"14:00","titel":"Lernen"},{"start":"21:30","titel":"Alt"}],$abend}"""))
    private val monday = LocalDate.of(2026, 12, 14)

    @Test fun readsVariantsInFileOrder() {
        val e = week.days.getValue(DayOfWeek.MONDAY).evening!!
        assertEquals(19 * 60, e.fromMin)
        assertEquals("zuhause", e.default)
        assertEquals(listOf("zuhause", "mensa"), e.variants.keys.toList())
        assertEquals("Zuhause", variantLabel("zuhause"))
        // Ältere Dateien ohne „abend“ unverändert.
        assertNull(ok(mo("""{"vorlage":[{"start":"07:00","titel":"A"}]}""")).days.getValue(DayOfWeek.MONDAY).evening)
    }

    @Test fun choiceReplacesBlocksFromAb() {
        val base = listOf(PlanBlock("Normal", LocalTime.of(5, 0)))
        fun titles(choice: String?) = week.planFor(base, dateOf(DayOfWeek.MONDAY), choice).map { it.title }
        assertEquals(listOf("Aufstehen", "Lernen", "Kochen", "Frei", "Schlafen"), titles(null)) // standard
        assertEquals(listOf("Aufstehen", "Lernen", "Weg zur Mensa", "Mensa", "Schlafen"), titles("mensa"))
        assertEquals(titles(null), titles("gibtsnicht")) // ungültige Wahl → standard
        // Ohne eigene Vorlage gilt der normale Tagesplan bis „ab“.
        val noTemplate = ok(mo("{$abend}"))
        assertEquals(listOf("Normal", "Kochen", "Frei", "Schlafen"), noTemplate.planFor(base, dateOf(DayOfWeek.MONDAY)).map { it.title })
    }

    @Test fun chipsOnlyBeforeAb() {
        assertTrue(week.openEvening(monday, LocalTime.of(18, 59)) != null)
        assertNull(week.openEvening(monday, LocalTime.of(19, 0)))
        assertNull(week.openEvening(monday.plusDays(1), LocalTime.of(10, 0)))
    }

    @Test fun napAlarmFollowsChoice() {
        val now = monday.atTime(15, 0)
        // zuhause: Schlafen 22:00 mit Wecker → Dienstag 06:00. mensa: kein Wecker.
        assertEquals(LocalDateTime.of(2026, 12, 15, 6, 0), nextBlockAlarm(week, now) { null })
        assertEquals(LocalDateTime.of(2026, 12, 22, 6, 0), nextBlockAlarm(week, now) { if (it == monday) "mensa" else null })
    }

    @Test fun askThirtyMinutesBeforeAbUnlessChosen() {
        assertEquals(monday.atTime(18, 30) to monday, nextEveningAsk(week, monday.atTime(10, 0)) { false })
        assertEquals(monday.plusDays(7).atTime(18, 30), nextEveningAsk(week, monday.atTime(10, 0)) { it == monday }?.first)
        assertEquals(monday.plusDays(7), nextEveningAsk(week, monday.atTime(18, 45)) { false }?.second)
        assertNull(nextEveningAsk(null, monday.atTime(10, 0)) { false })
    }

    @Test fun rejectsInvalidEvening() {
        fun err(a: String) = error(mo("""{"abend":$a}"""))
        val v = """"varianten":{"a":[{"start":"19:00","titel":"X"}]}"""
        assertTrue(err("""{"ab":"19:00","standard":"b",$v}""").contains("standard"))
        assertTrue(err("""{"ab":"25:00","standard":"a",$v}""").contains("ab"))
        assertTrue(err("""{"ab":"19:00","standard":"a","varianten":{}}""").contains("leer"))
        assertTrue(err("""{"ab":"20:00","standard":"a",$v}""").contains("vor „ab“"))
        assertTrue(err("""{"ab":"19:00","standard":"a",$v,"x":1}""").contains("unbekanntes Feld"))
        assertTrue(err("""{"ab":"19:00","standard":"a","varianten":{"a":"nein"}}""").contains("Liste"))
        assertTrue(err("""{"ab":"19:00","standard":"a","varianten":{"a":[{"start":"19:00","titel":"X","wecker":"ja"}]}}""").startsWith("Montag, Abend „a“, Block 1"))
        assertTrue(err("[]").contains("Objekt"))
    }
}

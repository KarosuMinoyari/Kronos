/* Unit-Tests zu DateEntries. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.WeekPlanMerge.mergeWeekJson
import de.oscar.tagesplan.global.logik.WeekPlanMerge.removeAllDatesJson
import de.oscar.tagesplan.global.logik.WeekPlanMerge.removeDateJson
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import de.oscar.tagesplan.global.logik.WeekRules.dateLabel
import de.oscar.tagesplan.global.logik.WeekRules.nextBlockAlarm
import de.oscar.tagesplan.global.logik.WeekRules.nextEveningAsk
import de.oscar.tagesplan.global.logik.WeekRules.openEvening
import de.oscar.tagesplan.global.logik.WeekRules.planFor
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.BlockColors.Blue
import de.oscar.tagesplan.global.ui.theme.BlockColors.Green
import de.oscar.tagesplan.global.ui.theme.BlockColors.Indigo
import de.oscar.tagesplan.kueche.logik.Ingredients.key
import de.oscar.tagesplan.tagesplan.logik.ShareImport.importSummary
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalTime
import org.json.JSONObject
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Ein Datum mit diesem Wochentag (Woche ab Montag, 14.12.2026), für Tests. */
fun dateOf(day: DayOfWeek): LocalDate = LocalDate.of(2026, 12, 14).plusDays(day.ordinal.toLong())

/** Unit-Tests zu DateEntries; die Testnamen beschreiben den jeweiligen Fall. */
class DateEntriesTest {
    private val base = listOf(
        PlanBlock("Aufstehen", LocalTime.of(6, 0), null, BlockColors.Blue),
        PlanBlock("Tag", LocalTime.of(7, 0), null, BlockColors.Green),
        PlanBlock("Schlafen", LocalTime.of(22, 0), null, BlockColors.Indigo),
    )
    private val week = """"wochenplan":{"do":[{"von":"08:00","bis":"10:00","titel":"Vorlesung","typ":"uni"},
        {"von":"14:00","bis":"15:00","titel":"Übung","typ":"uni"}],
        "so":{"vorlage":[{"start":"09:00","titel":"Ausschlafen"},{"start":"23:00","titel":"Schlafen"}]}}"""
    private val thu = LocalDate.of(2026, 12, 17)

    private fun ok(json: String) = (parseWeekPlan(json) as? WeekImport.Ok ?: error((parseWeekPlan(json) as WeekImport.Error).message))
    private fun err(json: String) = (parseWeekPlan(json) as WeekImport.Error).message
    private fun titles(w: WeekPlan, d: LocalDate) = w.planFor(base, d).map { formatClock(it.start) + " " + it.title }

    @Test fun singleDateAddsToWeekdayAndWinsOverlaps() {
        val r = ok("""{"version":3,$week,"daten":{"2026-12-17":{"notiz":"Prüfung","termine":[{"von":"09:00","bis":"11:00","titel":"Prüfung","typ":"uni"}]}}}""")
        assertEquals(1, r.newDates)
        // Vorlesung 08–10 überschneidet die Prüfung und fällt weg, die Übung bleibt.
        assertEquals(listOf("06:00 Aufstehen", "07:00 Tag", "09:00 Prüfung", "11:00 Tag", "14:00 Übung", "15:00 Tag", "22:00 Schlafen"), titles(r.week, thu))
        assertEquals("Prüfung", r.week.dateEntry(thu)?.note)
        // Der Donnerstag eine Woche später ist normal.
        assertEquals(listOf("Vorlesung", "Übung"), r.week.dayOn(thu.plusDays(7))!!.entries.map { it.title })
    }

    @Test fun shortListFormAndGermanDates() {
        val r = ok("""{"version":3,"daten":{"17.12.2026":[{"von":"10:00","bis":"11:00","titel":"Zahnarzt","typ":"nachhilfe"}]}}""")
        assertFalse(r.hasWeek)
        assertEquals(thu, r.week.dates.single().from)
        assertEquals(listOf("Zahnarzt"), r.week.dayOn(thu)!!.entries.map { it.title })
        assertNull(r.week.dayOn(thu.plusDays(1)))
    }

    @Test fun replaceModeAndRangesWithNestedDate() {
        val r = ok("""{"version":3,$week,"daten":{
            "2026-12-14 bis 2026-12-20":{"modus":"ersetzen","notiz":"Ferien"},
            "2026-12-17":{"termine":[{"von":"12:00","bis":"13:00","typ":"mensa"}]}}}""")
        // Ferienwoche: kein Wochentag, normaler Tagesplan.
        assertSame(base, r.week.planFor(base, dateOf(DayOfWeek.SUNDAY)))
        // Der kürzere Eintrag gilt (ergänzt den Donnerstag), nicht die Ferien.
        assertEquals(listOf("Vorlesung", "Mensa", "Übung"), r.week.dayOn(thu)!!.entries.map { it.title })
        assertEquals("Ferien", r.week.dateEntry(thu.minusDays(1))?.note)
    }

    @Test fun likeAnotherWeekday() {
        val r = ok("""{"version":3,$week,"daten":{"2026-12-17":{"wie":"so","notiz":"Feiertag"}}}""")
        assertEquals(listOf("09:00 Ausschlafen", "23:00 Schlafen"), titles(r.week, thu))
    }

    @Test fun ownTemplateOnDate() {
        val r = ok("""{"version":3,$week,"daten":{"2026-12-17":{"vorlage":[{"start":"05:00","titel":"Früh"},{"start":"21:00","titel":"Schlafen"}]}}}""")
        assertEquals(listOf("05:00 Früh", "08:00 Vorlesung", "10:00 Früh", "14:00 Übung", "15:00 Früh", "21:00 Schlafen"), titles(r.week, thu))
    }

    @Test fun periodLimitsWeekdaysButNotDates() {
        val r = ok("""{"version":3,"zeitraum":{"von":"2026-09-14","bis":"2026-12-18"},$week,
            "daten":{"2027-01-07":[{"von":"10:00","bis":"11:00","titel":"Nachprüfung","typ":"uni"}]}}""")
        assertTrue(r.week.dayOn(thu)!!.entries.isNotEmpty())
        assertNull(r.week.dayOn(thu.plusDays(7)))
        assertEquals(listOf("Nachprüfung"), r.week.dayOn(LocalDate.of(2027, 1, 7))!!.entries.map { it.title })
        // „wie“ nimmt den Wochentag auch außerhalb des Zeitraums.
        val like = ok("""{"version":3,"zeitraum":{"bis":"2026-12-01"},$week,"daten":{"2026-12-17":{"wie":"do"}}}""")
        assertEquals(2, like.week.dayOn(thu)!!.entries.size)
    }

    @Test fun eveningAndAlarmFollowTheDate() {
        val r = ok("""{"version":3,"daten":{"2026-12-17":{"vorlage":[{"start":"07:00","titel":"Tag"},{"start":"13:00","titel":"Nap","wecker":true},{"start":"13:30","titel":"Lernen"}],
            "abend":{"ab":"19:00","standard":"zuhause","varianten":{"zuhause":[{"start":"19:00","titel":"Kochen"}],"mensa":[{"start":"19:00","titel":"Mensa"}]}}}}}""")
        assertTrue(r.week.openEvening(thu, LocalTime.of(18, 0)) != null)
        assertNull(r.week.openEvening(thu.plusDays(7), LocalTime.of(18, 0)))
        assertEquals(thu.atTime(13, 30), nextBlockAlarm(r.week, thu.atTime(8, 0)))
        assertNull(nextBlockAlarm(r.week, thu.atTime(14, 0)))
        assertEquals(thu.atTime(18, 30) to thu, nextEveningAsk(r.week, thu.atTime(8, 0)) { false })
    }

    @Test fun clearErrors() {
        assertTrue(err("""{"version":2,"wochenplan":{},"daten":{}}""").contains("erst ab Version 3"))
        assertTrue(err("""{"version":3}""").contains("Weder"))
        assertTrue(err("""{"version":3,"daten":{"2026-13-01":[]}}""").contains("kein gültiges Datum"))
        assertTrue(err("""{"version":3,"daten":{"2026-12-20 bis 2026-12-10":[]}}""").contains("vor dem Anfang"))
        assertTrue(err("""{"version":3,"daten":{"2026-12-17":{"modus":"weg"}}}""").contains("ergaenzen, ersetzen"))
        assertTrue(err("""{"version":3,"daten":{"2026-12-17":{"modus":"ersetzen","wie":"so"}}}""").contains("„wie“ geht nur"))
        assertTrue(err("""{"version":3,"daten":{"2026-12-17":{"wie":"sonntag"}}}""").contains("Erlaubt: mo"))
        assertTrue(err("""{"version":3,"daten":{"2026-12-17":{"datum":"x"}}}""").contains("unbekanntes Feld „datum“"))
        assertTrue(err("""{"version":3,"daten":{"2026-12-14 bis 2026-12-17":[],"2026-12-16 bis 2026-12-20":[]}}""").contains("überschneiden sich"))
        assertTrue(err("""{"version":3,"daten":{"2026-12-17":[],"17.12.2026":[]}}""").contains("überschneiden sich"))
        assertTrue(err("""{"version":3,"daten":{"2026-01-01 bis 2027-06-01":[]}}""").contains("länger als"))
        assertTrue(err("""{"version":3,"daten":{"2026-12-17":[{"von":"10:00","bis":"09:00","titel":"X","typ":"uni"}]}}""").startsWith("Do 17.12.2026, Termin 1"))
        assertTrue(err("""{"version":3,"zeitraum":{"von":"2026-12-20","bis":"2026-12-01"},"daten":{}}""").contains("vor „von“"))
        assertTrue(err("""{"version":3,"daten":{},"extra":1}""").contains("Unbekanntes Feld „extra“"))
    }

    @Test fun mergeKeepsWeekdaysAndAddsDates() {
        val today = LocalDate.of(2026, 12, 15)
        val stored = """{"version":2,$week}"""
        val merged = mergeWeekJson(stored, """{"version":3,"daten":{"2026-12-17":{"wie":"so"}}}""", today)
        val w = ok(merged).week
        assertEquals(2, w.days.getValue(DayOfWeek.THURSDAY).entries.size)
        assertEquals(1, w.dates.size)

        // Neuer Eintrag für denselben Tag ersetzt den alten; ein anderer Tag kommt dazu; abgelaufene fallen weg.
        val withOld = mergeWeekJson(merged, """{"version":3,"daten":{"2026-10-01":[]}}""", today)
        assertEquals(1, ok(withOld).week.dates.size) // 01.10. ist über 40 Tage vorbei
        val second = mergeWeekJson(merged, """{"version":3,"daten":{"17.12.2026":{"notiz":"neu"},"2026-12-18":[]}}""", today)
        val dates = ok(second).week.dates
        assertEquals(listOf("neu", ""), dates.map { it.note })

        // Eine Datei mit Wochenplan ersetzt die Wochentage und behält die Daten.
        val newWeek = mergeWeekJson(second, """{"version":2,"wochenplan":{"mo":[]}}""", today)
        val nw = ok(newWeek).week
        assertTrue(nw.days.getValue(DayOfWeek.THURSDAY).entries.isEmpty())
        assertEquals(2, nw.dates.size)
        assertEquals(3, JSONObject(newWeek).getInt("version"))

        // Ein Zeitraum, der einen gespeicherten Tag ganz enthält, lässt ihn stehen (der kürzere gilt weiter).
        val holidays = mergeWeekJson(second, """{"version":3,"daten":{"2026-12-14 bis 2026-12-31":{"modus":"ersetzen"}}}""", today)
        assertEquals(3, ok(holidays).week.dates.size)
    }

    @Test fun removeDates() {
        val stored = """{"version":3,$week,"daten":{"2026-12-17":[],"2026-12-18":[]}}"""
        val one = removeDateJson(stored, "2026-12-17")!!
        assertEquals(listOf("2026-12-18"), ok(one).week.dates.map { it.key })
        assertEquals(0, ok(removeAllDatesJson(stored)!!).week.dates.size)
        assertNull(removeDateJson("""{"version":3,"daten":{"2026-12-17":[]}}""", "2026-12-17"))
        assertNull(removeAllDatesJson("""{"version":3,"daten":{"2026-12-17":[]}}"""))
    }

    @Test fun labels() {
        assertEquals("Do 17.12.2026", dateLabel(thu))
        assertEquals("Mo 21.12.2026 – Mi 06.01.2027", dateLabel(LocalDate.of(2026, 12, 21), LocalDate.of(2027, 1, 6)))
        assertEquals("1 Datum übernommen. Wochentage unverändert.", importSummary(ok("""{"version":3,"daten":{"2026-12-17":[]}}"""), true))
        assertEquals(
            "Wochenplan übernommen: 2 Tage, 1 Datum (bisherige Wochentage ersetzt).",
            importSummary(ok("""{"version":3,$week,"daten":{"2026-12-17":[]}}"""), true),
        )
    }
}

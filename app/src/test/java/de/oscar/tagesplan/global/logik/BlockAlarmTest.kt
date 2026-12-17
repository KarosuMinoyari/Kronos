/* Unit-Tests zu BlockAlarm. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import de.oscar.tagesplan.global.logik.WeekRules.nextBlockAlarm
import java.time.LocalDateTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu BlockAlarm; die Testnamen beschreiben den jeweiligen Fall. */
class BlockAlarmTest {
    private fun ok(json: String) = (parseWeekPlan(json) as WeekImport.Ok).week
    private fun error(json: String) = (parseWeekPlan(json) as WeekImport.Error).message

    // Montag: Nap 13:30 mit Wecker → klingelt 13:50 (Start des nächsten Blocks). Schlafen 22:00 mit Wecker → Dienstag 05:45.
    private val week = ok(
        """{"version":2,"wochenplan":{"mo":{"vorlage":[
            {"start":"05:45","titel":"Aufstehen"},{"start":"13:30","titel":"Nap","wecker":true},
            {"start":"13:50","titel":"Lernen","wecker":false},{"start":"22:00","titel":"Schlafen","wecker":true}]}}}""",
    )

    @Test fun readsFieldDefaultFalse() {
        val blocks = week.days.getValue(java.time.DayOfWeek.MONDAY).template!!
        assertEquals(listOf(false, true, false, true), blocks.map { it.alarm })
        // Ältere Dateien ohne das Feld: kein Wecker.
        val old = ok("""{"version":2,"wochenplan":{"mo":{"vorlage":[{"start":"07:00","titel":"A"}]}}}""")
        assertFalse(old.days.getValue(java.time.DayOfWeek.MONDAY).template!!.single().alarm)
        assertNull(nextBlockAlarm(old, LocalDateTime.of(2026, 12, 14, 8, 0)))
    }

    @Test fun rejectsInvalidValues() {
        for (v in listOf("\"true\"", "1", "\"ja\"", "{}")) {
            val msg = error("""{"version":2,"wochenplan":{"mo":{"vorlage":[{"start":"07:00","titel":"A","wecker":$v}]}}}""")
            assertTrue(msg, msg.startsWith("Montag, Vorlage-Block 1") && msg.contains("wecker"))
        }
    }

    @Test fun ringsAtBlockEndOnlyOnItsDay() {
        val monday = LocalDateTime.of(2026, 12, 14, 8, 0) // 14.12.2026 ist ein Montag
        assertEquals(monday.withHour(13).withMinute(50), nextBlockAlarm(week, monday))
        // Nach 13:50 kommt das Ende von Schlafen am Dienstag 05:45 (über Mitternacht).
        assertEquals(LocalDateTime.of(2026, 12, 15, 5, 45), nextBlockAlarm(week, monday.withHour(14)))
        // Dienstag ohne Vorlage: nächster Wecker erst am nächsten Montag 13:50.
        assertEquals(LocalDateTime.of(2026, 12, 21, 13, 50), nextBlockAlarm(week, LocalDateTime.of(2026, 12, 15, 6, 0)))
        // Genau zur Endzeit ist sie vorbei (nicht doppelt klingeln).
        assertEquals(LocalDateTime.of(2026, 12, 15, 5, 45), nextBlockAlarm(week, monday.withHour(13).withMinute(50)))
        assertNull(nextBlockAlarm(null, monday))
    }
}

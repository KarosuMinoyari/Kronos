/* Unit-Tests zu DateWake. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.alarm.ScreenLog.sessions
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.WakeRules.lastSleepWindow
import de.oscar.tagesplan.global.logik.WakeRules.nextWakeTime
import de.oscar.tagesplan.global.logik.WakeRules.scoreMorning
import de.oscar.tagesplan.global.logik.WakeRules.sleepPoints
import de.oscar.tagesplan.global.logik.WakeRules.sleepSpanOn
import de.oscar.tagesplan.global.logik.WakeRules.wakePoints
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import de.oscar.tagesplan.global.logik.WeekRules.planFor
import de.oscar.tagesplan.global.logik.WeekRules.templateOn
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.BlockColors.Blue
import de.oscar.tagesplan.global.ui.theme.BlockColors.Green
import de.oscar.tagesplan.global.ui.theme.BlockColors.Indigo
import de.oscar.tagesplan.quests.logik.Night
import de.oscar.tagesplan.quests.logik.NightRatingRules.NIGHT_DEFAULT_START
import de.oscar.tagesplan.quests.logik.NightRatingRules.nightAt
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Wecker, Schlafzeit und Nacht-Rating folgen dem Plan des jeweiligen Datums (Wochentag, Datum, Vorlage, Abend-Wahl, Termine). */
/** Unit-Tests zu DateWake; die Testnamen beschreiben den jeweiligen Fall. */
class DateWakeTest {
    private val base = listOf(
        PlanBlock("Aufstehen", LocalTime.of(6, 0), null, BlockColors.Blue, points = 20),
        PlanBlock("Tag", LocalTime.of(7, 0), null, BlockColors.Green),
        PlanBlock("Schlafen", LocalTime.of(22, 0), null, BlockColors.Indigo, points = 30),
    )
    // Mo 14.12.2026. Sonntag eigene Vorlage (später aufstehen), Mittwoch Abend-Wahl, Ferien 21.12.–03.01. ohne Aufstehen/Schlafen,
    // Do 17.12. früher aufstehen, Di 15.12. Termin über den Schlafbeginn.
    private val week = (parseWeekPlan(
        """{"version":3,"wochenplan":{
            "so":{"vorlage":[{"start":"09:00","titel":"Aufstehen","punkte":20},{"start":"10:00","titel":"Sonntag"},{"start":"23:00","titel":"Schlafen","punkte":30}]},
            "mi":{"abend":{"ab":"19:00","standard":"zuhause","varianten":{
                "zuhause":[{"start":"19:00","titel":"Essen"},{"start":"22:00","titel":"Schlafen","punkte":30}],
                "party":[{"start":"19:00","titel":"Party"},{"start":"23:45","titel":"Schlafen","punkte":30}]}}}},
          "daten":{
            "2026-12-21 bis 2027-01-03":{"modus":"ersetzen","notiz":"Ferien","vorlage":[{"start":"10:00","titel":"Ferien"}]},
            "2026-12-17":{"vorlage":[{"start":"04:30","titel":"Aufstehen","punkte":20},{"start":"05:00","titel":"Reise"},{"start":"22:00","titel":"Schlafen","punkte":30}]},
            "2026-12-15":[{"von":"21:00","bis":"23:30","titel":"Konzert","typ":"nachhilfe"}]}}""",
    ) as WeekImport.Ok).week

    private val days: DayPlans = { d -> week.planFor(base, d) }
    private val templates: DayPlans = { d -> week.templateOn(base, d) }
    private fun at(y: Int, mo: Int, d: Int, h: Int, m: Int) = LocalDate.of(y, mo, d).atTime(h, m)

    @Test fun wakeFollowsWeekdayTemplateAndSingleDate() {
        assertEquals(at(2026, 12, 19, 6, 0), nextWakeTime(templates, at(2026, 12, 18, 7, 0)))   // Samstag: Tagesplan
        assertEquals(at(2026, 12, 20, 9, 0), nextWakeTime(templates, at(2026, 12, 19, 22, 0)))  // Sonntag: Vorlage
        assertEquals(at(2026, 12, 17, 4, 30), nextWakeTime(templates, at(2026, 12, 16, 22, 0))) // Datum mit früherer Vorlage
    }

    @Test fun holidayWithoutWakeBlockSkipsToTheDayAfter() {
        // Zwei Wochen Ferien ohne „Aufstehen“: kein Wecker, der nächste ist am Montag danach.
        assertEquals(at(2027, 1, 4, 6, 0), nextWakeTime(templates, at(2026, 12, 20, 10, 0)))
        assertNull(nextWakeTime({ listOf(PlanBlock("Ferien", LocalTime.of(10, 0))) }, at(2026, 12, 20, 10, 0)))
    }

    @Test fun sleepEndsWithTheFirstBlockOfTheNextDaysPlan() {
        // Samstag 22:00 bis Sonntag 09:00 (Sonntag steht später auf), Sonntag 23:00 bis Montag 06:00.
        assertEquals(at(2026, 12, 19, 22, 0) to at(2026, 12, 20, 9, 0), lastSleepWindow(days, at(2026, 12, 20, 8, 0)))
        assertEquals(at(2026, 12, 13, 23, 0) to at(2026, 12, 14, 6, 0), lastSleepWindow(days, at(2026, 12, 14, 5, 0)))
    }

    @Test fun appointmentAndEveningChoiceMoveTheSleepStart() {
        // Konzert bis 23:30 über dem Schlafbeginn: die Schlafzeit beginnt danach.
        assertEquals(at(2026, 12, 15, 23, 30), sleepSpanOn(days, LocalDate.of(2026, 12, 15))!!.from)
        // Mittwoch mit Abend-Wahl „party“: Schlafen erst 23:45.
        val party: DayPlans = { d -> week.planFor(base, d, "party") }
        assertEquals(at(2026, 12, 16, 23, 45), sleepSpanOn(party, LocalDate.of(2026, 12, 16))!!.from)
        assertEquals(at(2026, 12, 16, 22, 0), sleepSpanOn(days, LocalDate.of(2026, 12, 16))!!.from)
    }

    @Test fun nightRatingUsesEachNightsPlan() {
        assertEquals(Night(LocalDate.of(2026, 12, 20), LocalTime.of(23, 0)), nightAt(days, at(2026, 12, 20, 23, 30)))
        assertNull(nightAt(days, at(2026, 12, 20, 22, 30))) // Sonntag erst ab 23:00
        // Ferientag ohne „Schlafen“: Ersatz-Nacht ab 22:00, auch wenn der Vortag einen Schlafblock hatte.
        assertEquals(Night(LocalDate.of(2026, 12, 21), NIGHT_DEFAULT_START), nightAt(days, at(2026, 12, 21, 22, 30)))
    }

    @Test fun morningScoreUsesTheDaysOwnBlocks() {
        // Sonntag: Wecker 09:00 (Vorlage), Schlafzeit Samstag 22:00 bis 09:00 mit 10 Min Bildschirm.
        val sessions = listOf(ScreenSession(at(2026, 12, 20, 2, 0), at(2026, 12, 20, 2, 10)))
        val score = scoreMorning(templates, days, sessions, at(2026, 12, 20, 9, 0), at(2026, 12, 20, 9, 10))
        assertEquals(MorningScore(wakePoints = 20, sleepPoints = 25, screenMinutes = 10, minutesLate = 10), score)
        // Nacht ohne Block „Schlafen“: keine Schlaf-Punkte und keine Bildschirmzeit (zählt im Rating nicht als perfekt).
        val noSleep: DayPlans = { listOf(PlanBlock("Aufstehen", LocalTime.of(6, 0), points = 20), PlanBlock("Tag", LocalTime.of(7, 0))) }
        val none = scoreMorning(noSleep, noSleep, sessions, at(2026, 12, 20, 6, 0), at(2026, 12, 20, 6, 5))
        assertEquals(MorningScore(wakePoints = 20, sleepPoints = 0, screenMinutes = null, minutesLate = 5), none)
    }
}

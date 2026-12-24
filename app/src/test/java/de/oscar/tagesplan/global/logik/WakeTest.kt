/* Unit-Tests zu Wake. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.WakeRules.countedScreenSeconds
import de.oscar.tagesplan.global.logik.WakeRules.lastSleepWindow
import de.oscar.tagesplan.global.logik.WakeRules.nextWakeTime
import de.oscar.tagesplan.global.logik.WakeRules.scoreMorning
import de.oscar.tagesplan.global.logik.WakeRules.sleepPoints
import de.oscar.tagesplan.global.logik.WakeRules.wakePoints
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit-Tests zu Wake; die Testnamen beschreiben den jeweiligen Fall. */
class WakeTest {
    private val day = LocalDate.of(2026, 12, 14)
    private fun at(h: Int, m: Int, s: Int = 0, d: LocalDate = day) = d.atTime(h, m, s)
    private val wake = at(5, 45)

    @Test
    fun weckzeit_verschiebungNachVornUndHinten() {
        assertEquals(at(6, 30), nextWakeTime({ DefaultPlan }, at(3, 0), 45))
        assertEquals(at(5, 0), nextWakeTime({ DefaultPlan }, at(3, 0), -45))
        assertEquals(at(5, 45, d = day.plusDays(1)), nextWakeTime({ DefaultPlan }, at(5, 45), 0))
    }

    @Test
    fun weckzeit_einmaligeAenderungGiltNurFuerIhrenTag() {
        val tomorrow = day.plusDays(1)
        val once = at(7, 30, d = tomorrow)
        // Am Abend davor: der nächste Morgen nimmt die einmalige Zeit.
        assertEquals(once, nextWakeTime({ DefaultPlan }, at(22, 0), 0, once))
        // Danach (am Morgen selbst nach dem Wecker) gilt wieder die Standard-Weckzeit des Folgetags.
        assertEquals(at(5, 45, d = tomorrow.plusDays(1)), nextWakeTime({ DefaultPlan }, once, 0, once))
        // Eine Änderung für einen anderen Tag ändert nichts.
        assertEquals(at(5, 45, d = tomorrow), nextWakeTime({ DefaultPlan }, at(22, 0), 0, at(7, 30, d = tomorrow.plusDays(3))))
        // Nach Mitternacht gilt sie noch für den heutigen Morgen.
        assertEquals(once, nextWakeTime({ DefaultPlan }, at(1, 0, d = tomorrow), 0, once))
    }

    @Test
    fun drehrad_vonEineStundeVorSchlafenBisZurWeckzeit() {
        assertEquals(false, WakeRules.wheelVisible(DefaultPlan, LocalTime.of(20, 59)))
        assertEquals(true, WakeRules.wheelVisible(DefaultPlan, LocalTime.of(21, 0)))
        assertEquals(true, WakeRules.wheelVisible(DefaultPlan, LocalTime.of(23, 30)))
        assertEquals(true, WakeRules.wheelVisible(DefaultPlan, LocalTime.of(3, 0)))
        assertEquals(false, WakeRules.wheelVisible(DefaultPlan, LocalTime.of(5, 45)))
        assertEquals(false, WakeRules.wheelVisible(listOf(PlanBlock("Aufstehen", LocalTime.of(7, 0))), LocalTime.of(23, 0)))
    }

    @Test
    fun weckzeit_heuteOderMorgen() {
        assertEquals(at(5, 45), nextWakeTime(DefaultPlan, at(3, 0)))
        assertEquals(at(5, 45, d = day.plusDays(1)), nextWakeTime(DefaultPlan, at(5, 45)))
        assertEquals(at(5, 45, d = day.plusDays(1)), nextWakeTime(DefaultPlan, at(22, 0)))
    }

    @Test
    fun weckzeit_folgtBearbeitetemPlan_undFehltOhneAufstehen() {
        val plan = listOf(PlanBlock("Aufstehen", LocalTime.of(7, 10)), PlanBlock("Schlafen", LocalTime.of(23, 0)))
        assertEquals(at(7, 10), nextWakeTime(plan, at(6, 0)))
        assertNull(nextWakeTime(listOf(PlanBlock("Lernen", LocalTime.of(8, 0))), at(6, 0)))
    }

    @Test
    fun aufstehPunkte_grenzen() {
        assertEquals(20, wakePoints(20, wake, at(5, 40))) // vor der Weckzeit
        assertEquals(20, wakePoints(20, wake, at(6, 0)))   // genau 15 Min
        assertEquals(10, wakePoints(20, wake, at(6, 0, 1)))
        assertEquals(10, wakePoints(20, wake, at(6, 15)))  // genau 30 Min
        assertEquals(0, wakePoints(20, wake, at(6, 15, 1)))
    }

    @Test
    fun schlafzeit_fenster_ueberMitternacht() {
        assertEquals(at(22, 0, d = day.minusDays(1)) to at(5, 45), lastSleepWindow(DefaultPlan, at(6, 0)))
        assertEquals(at(22, 0) to at(5, 45, d = day.plusDays(1)), lastSleepWindow(DefaultPlan, at(23, 0)))
    }

    @Test
    fun schlafwertung_toleranz_abzug_null() {
        val night = at(22, 0, d = day.minusDays(1))
        val short = ScreenSession(at(2, 0), at(2, 1))          // 60 s: Uhrzeit prüfen, zählt nicht
        val ten = ScreenSession(at(3, 0), at(3, 10))           // 10 Min
        val before = ScreenSession(at(21, 0, d = day.minusDays(1)), at(22, 5, d = day.minusDays(1))) // nur 5 Min im Fenster
        assertEquals(0L, countedScreenSeconds(listOf(short), night, wake))
        assertEquals(15 * 60L, countedScreenSeconds(listOf(short, ten, before), night, wake))
        assertEquals(30, sleepPoints(30, 0))
        assertEquals(29, sleepPoints(30, 1))       // angefangene Minute zählt
        assertEquals(15, sleepPoints(30, 30 * 60))
        assertEquals(0, sleepPoints(30, 60 * 60))
        assertEquals(0, sleepPoints(30, 90 * 60))
    }

    @Test
    fun morgen_wertung_gesamt() {
        val sessions = listOf(ScreenSession(at(1, 0), at(1, 20)), ScreenSession(at(5, 50), at(5, 55))) // zweite nach dem Ende
        val score = scoreMorning(DefaultPlan, sessions, wake, at(5, 55))
        assertEquals(MorningScore(wakePoints = 20, sleepPoints = 20, screenMinutes = 20, minutesLate = 10), score)
        assertEquals(10, scoreMorning(DefaultPlan, emptyList(), wake, at(6, 10)).wakePoints)
    }
}

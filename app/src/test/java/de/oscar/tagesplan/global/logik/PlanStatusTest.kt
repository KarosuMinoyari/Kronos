/* Unit-Tests zu PlanStatus. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.daySegments
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanClock.formatRemaining
import de.oscar.tagesplan.global.logik.PlanClock.millisToNextMinute
import de.oscar.tagesplan.global.logik.PlanClock.planStatusAt
import de.oscar.tagesplan.nachtmodus.logik.NightMode.nextStart
import java.time.Duration
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit-Tests zu PlanStatus; die Testnamen beschreiben den jeweiligen Fall. */
class PlanStatusTest {

    private fun at(hour: Int, minute: Int, second: Int = 0): PlanStatus =
        planStatusAt(LocalTime.of(hour, minute, second), DefaultPlan)

    private fun assertStatus(
        status: PlanStatus,
        current: String,
        remaining: Duration,
        progress: Float,
        next: String,
        nextStart: LocalTime,
    ) {
        assertEquals(current, status.current.title)
        assertEquals(remaining, status.remaining)
        assertEquals(progress, status.progress, 0.0001f)
        assertEquals(next, status.next.title)
        assertEquals(nextStart, status.next.start)
    }


    @Test
    fun at0530_nochSchlafen() = assertStatus(
        at(5, 30), "Schlafen", Duration.ofMinutes(15), 450f / 465f,
        "Aufstehen und Frühstück", LocalTime.of(5, 45),
    )

    @Test
    fun at0550_aufstehen() = assertStatus(
        at(5, 50), "Aufstehen und Frühstück", Duration.ofMinutes(10), 5f / 15f,
        "Freizeit", LocalTime.of(6, 0),
    )

    @Test
    fun at0610_freizeit() = assertStatus(
        at(6, 10), "Freizeit", Duration.ofMinutes(5), 10f / 15f,
        "Vorbereitung", LocalTime.of(6, 15),
    )

    @Test
    fun at1340_nap() = assertStatus(
        at(13, 40), "Nap", Duration.ofMinutes(10), 0.5f,
        "Lernen", LocalTime.of(13, 50),
    )

    @Test
    fun at2145_handyWeg() = assertStatus(
        at(21, 45), "Handy weg", Duration.ofMinutes(15), 0.5f,
        "Schlafen", LocalTime.of(22, 0),
    )

    @Test
    fun at2330_schlafenVorMitternacht() = assertStatus(
        at(23, 30), "Schlafen", Duration.ofMinutes(375), 90f / 465f,
        "Aufstehen und Frühstück", LocalTime.of(5, 45),
    )

    @Test
    fun at0200_schlafenNachMitternacht() = assertStatus(
        at(2, 0), "Schlafen", Duration.ofMinutes(225), 240f / 465f,
        "Aufstehen und Frühstück", LocalTime.of(5, 45),
    )


    @Test
    fun at2200_schlafenBeginnt() = assertStatus(
        at(22, 0), "Schlafen", Duration.ofMinutes(465), 0f,
        "Aufstehen und Frühstück", LocalTime.of(5, 45),
    )

    @Test
    fun at215959_handyWegLetzteSekunde() = assertStatus(
        at(21, 59, 59), "Handy weg", Duration.ofSeconds(1), 1799f / 1800f,
        "Schlafen", LocalTime.of(22, 0),
    )

    @Test
    fun at0545_aufstehenBeginnt() = assertStatus(
        at(5, 45), "Aufstehen und Frühstück", Duration.ofMinutes(15), 0f,
        "Freizeit", LocalTime.of(6, 0),
    )

    @Test
    fun at054459_schlafenLetzteSekunde() = assertStatus(
        at(5, 44, 59), "Schlafen", Duration.ofSeconds(1), 27899f / 27900f,
        "Aufstehen und Frühstück", LocalTime.of(5, 45),
    )

    @Test
    fun atMitternacht_schlafenLaeuftWeiter() = assertStatus(
        at(0, 0), "Schlafen", Duration.ofMinutes(345), 120f / 465f,
        "Aufstehen und Frühstück", LocalTime.of(5, 45),
    )

    @Test
    fun at0800_uniBisMensa() = assertStatus(
        at(8, 0), "Uni", Duration.ofMinutes(300), 0f,
        "Mensa", LocalTime.of(13, 0),
    )


    @Test
    fun unsortierterPlanWirdSortiert() {
        val plan = listOf(
            PlanBlock("B", LocalTime.of(12, 0)),
            PlanBlock("A", LocalTime.of(8, 0)),
        )
        val status = planStatusAt(LocalTime.of(7, 0), plan)
        assertEquals("B", status.current.title)
        assertEquals(Duration.ofHours(1), status.remaining)
        assertEquals("A", status.next.title)
    }

    @Test
    fun einzelnerBlockDauert24Stunden() {
        val plan = listOf(PlanBlock("Alles", LocalTime.of(6, 0)))
        val status = planStatusAt(LocalTime.of(18, 0), plan)
        assertEquals("Alles", status.current.title)
        assertEquals(Duration.ofHours(12), status.remaining)
        assertEquals(0.5f, status.progress, 0.0001f)
        assertEquals("Alles", status.next.title)
    }

    @Test(expected = IllegalArgumentException::class)
    fun leererPlanIstUngueltig() {
        planStatusAt(LocalTime.NOON, emptyList())
    }


    @Test
    fun daySegments_deckenDenTagLueckenlosAb() {
        val segments = daySegments(DefaultPlan)
        assertEquals(16, segments.size) // 15 Blöcke, Schlafen über Mitternacht geteilt
        assertEquals(0, segments.first().startSec)
        assertEquals(24 * 3600, segments.last().endSec)
        segments.zipWithNext().forEach { (a, b) -> assertEquals(a.endSec, b.startSec) }
        // Vor 05:45 und ab 22:00 läuft Schlafen.
        assertEquals("Schlafen", segments.first().block.title)
        assertEquals(5 * 3600 + 45 * 60, segments.first().endSec)
        assertEquals("Schlafen", segments.last().block.title)
    }

    @Test
    fun daySegments_planAbMitternachtOhneVorspann() {
        val plan = listOf(PlanBlock("A", LocalTime.MIDNIGHT), PlanBlock("B", LocalTime.NOON))
        val segments = daySegments(plan)
        assertEquals(listOf("A", "B"), segments.map { it.block.title })
        assertEquals(12 * 3600, segments[0].endSec)
    }


    @Test
    fun formatRemaining_unterEinerStunde() {
        assertEquals("1 Min", formatRemaining(Duration.ofSeconds(1)))
        assertEquals("30 Min", formatRemaining(Duration.ofMinutes(30)))
        assertEquals("30 Min", formatRemaining(Duration.ofSeconds(29 * 60 + 1)))
        assertEquals("59 Min", formatRemaining(Duration.ofMinutes(59)))
    }

    @Test
    fun formatRemaining_abEinerStunde() {
        assertEquals("1 Std 0 Min", formatRemaining(Duration.ofSeconds(59 * 60 + 1)))
        assertEquals("1 Std 0 Min", formatRemaining(Duration.ofMinutes(60)))
        assertEquals("1 Std 1 Min", formatRemaining(Duration.ofMinutes(61)))
        assertEquals("5 Std 30 Min", formatRemaining(Duration.ofMinutes(330)))
        assertEquals("7 Std 0 Min", formatRemaining(Duration.ofMinutes(420)))
    }

    @Test
    fun millisToNextMinute_bisZumMinutenwechsel() {
        assertEquals(60_000L, millisToNextMinute(LocalTime.of(9, 0)))
        assertEquals(30_000L, millisToNextMinute(LocalTime.of(9, 0, 30)))
        assertEquals(1L, millisToNextMinute(LocalTime.of(9, 0, 59, 999_000_000)))
    }

    @Test
    fun formatClock_zweistellig() {
        assertEquals("05:00", formatClock(LocalTime.of(5, 0)))
        assertEquals("13:50", formatClock(LocalTime.of(13, 50)))
    }
}

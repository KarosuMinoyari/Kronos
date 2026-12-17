/* Unit-Tests zu PlanEdit. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.daySegments
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanClock.planStatusAt
import de.oscar.tagesplan.global.logik.PlanCodec.validatePlan
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.moveBlock
import de.oscar.tagesplan.global.logik.PlanEditing.placeBlock
import de.oscar.tagesplan.global.logik.PlanEditing.removeBlock
import de.oscar.tagesplan.global.logik.PlanEditing.resizeBoundary
import de.oscar.tagesplan.global.logik.PlanEditing.snapMinute
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu PlanEdit; die Testnamen beschreiben den jeweiligen Fall. */
class PlanEditTest {
    private val plan = DefaultPlan.sortedBy { it.start }
    private fun idx(title: String, plan: List<PlanBlock> = this.plan) = plan.indexOfFirst { it.title == title }
    private fun idxAt(h: Int, m: Int, plan: List<PlanBlock> = this.plan) = plan.indexOfFirst { it.start == LocalTime.of(h, m) }
    private fun List<PlanBlock>.show() = map { "${formatClock(it.start)} ${it.title}" }
    private fun ok(r: EditResult) = (r as EditResult.Ok).plan.also { assertNull(validatePlan(it)) }

    @Test
    fun einrasten_fuenfMinuten_umMitternacht() {
        assertEquals(500, snapMinute(498.4f))
        assertEquals(505, snapMinute(503f))
        assertEquals(0, snapMinute(1439f))
        assertEquals(1435, snapMinute(-4f))
    }


    @Test
    fun grenzeZiehen_nachbarnPassenSichAn() {
        // Grenze Mensa|Nap (13:30) auf 13:40: Mensa länger, Nap kürzer, Rest gleich.
        val p = resizeBoundary(plan, idx("Nap"), 13 * 60 + 40)
        assertEquals(LocalTime.of(13, 40), p[idx("Nap", p)].start)
        assertEquals(plan.size, p.size)
    }

    @Test
    fun grenzeZiehen_begrenztAufMindestlaenge() {
        // Nap (13:30–13:50) nach unten über das Ende hinaus: bleibt 5 Minuten lang.
        val p = resizeBoundary(plan, idx("Nap"), 15 * 60)
        assertEquals(LocalTime.of(13, 45), p[idx("Nap", p)].start)
        // Nach oben über Mensa (13:00) hinaus: Mensa behält 5 Minuten.
        val q = resizeBoundary(plan, idx("Nap"), 12 * 60)
        assertEquals(LocalTime.of(13, 5), q[idx("Nap", q)].start)
    }

    @Test
    fun grenzeZiehen_ueberMitternacht() {
        // Aufstehen (05:45) früher auf 05:00: Schlafen (seit 22:00) wird kürzer.
        val p = resizeBoundary(plan, idx("Aufstehen und Frühstück"), 5 * 60)
        assertEquals("Schlafen", planStatusAt(LocalTime.of(4, 59), p).current.title)
        assertEquals("Aufstehen und Frühstück", planStatusAt(LocalTime.of(5, 0), p).current.title)
    }


    @Test
    fun verschieben_zwischenNachbarn_beideGrenzenWandern() {
        // Mensa 13:00 → 12:50: Uni endet 12:50, Nap beginnt 13:20 (Nap dadurch 30 statt 20 Minuten).
        val p = ok(moveBlock(plan, idx("Mensa"), 12 * 60 + 50))
        assertEquals(LocalTime.of(12, 50), p[idx("Mensa", p)].start)
        assertEquals(LocalTime.of(13, 20), p[idx("Nap", p)].start)
        assertEquals(plan.size, p.size)
    }

    @Test
    fun verschieben_weit_springtUndTeiltZiel() {
        // Nap (20 Min) nach 19:00: Mensa füllt 13:00–13:50, Nap teilt „Discord und frei“.
        val p = ok(moveBlock(plan, idx("Nap"), 19 * 60))
        assertEquals("Mensa", planStatusAt(LocalTime.of(13, 40), p).current.title)
        assertEquals("Nap", planStatusAt(LocalTime.of(19, 10), p).current.title)
        assertEquals("Discord und frei", planStatusAt(LocalTime.of(19, 20), p).current.title)
        assertEquals("Licht dimmen", planStatusAt(LocalTime.of(21, 0), p).current.title)
    }

    @Test
    fun verschieben_aufBelegteStartzeit_abgelehnt() {
        val r = moveBlock(plan, idx("Nap"), 18 * 60) // dort beginnt „Discord und frei“
        assertTrue(r is EditResult.Rejected)
    }


    private val sport = PlanBlock("Sport", LocalTime.MIDNIGHT)

    @Test
    fun einsetzen_teiltBlock_derDanachWeiterlaeuft() {
        val p = ok(placeBlock(plan, sport, 16 * 60, 30))
        assertEquals("Sport", planStatusAt(LocalTime.of(16, 15), p).current.title)
        assertEquals("Lernen", planStatusAt(LocalTime.of(16, 30), p).current.title)
        assertEquals(plan.size + 2, p.size)
    }

    @Test
    fun einsetzen_zuLang_endetAmNaechstenBlock_nichtsUeberschrieben() {
        val p = ok(placeBlock(plan, sport, 17 * 60 + 30, 120))
        assertEquals("Sport", planStatusAt(LocalTime.of(17, 55), p).current.title)
        assertEquals("Kochen und Abendessen", planStatusAt(LocalTime.of(18, 0), p).current.title)
        assertEquals(plan.size + 1, p.size)
    }

    @Test
    fun einsetzen_ueberMitternacht() {
        val p = ok(placeBlock(plan, sport, 23 * 60, 30))
        assertEquals("Sport", planStatusAt(LocalTime.of(23, 10), p).current.title)
        assertEquals("Schlafen", planStatusAt(LocalTime.of(2, 0), p).current.title)
    }

    @Test
    fun einsetzen_aufStartzeit_abgelehnt() {
        val r = placeBlock(plan, sport, 13 * 60, 30)
        assertTrue((r as EditResult.Rejected).reason.contains("13:00"))
    }


    @Test
    fun loeschen_vorigerFuelltLuecke_letzterBleibt() {
        val p = ok(removeBlock(plan, idx("Nap")))
        assertEquals("Mensa", planStatusAt(LocalTime.of(13, 45), p).current.title)
        val single = listOf(PlanBlock("Alles", LocalTime.NOON))
        assertTrue(removeBlock(single, 0) is EditResult.Rejected)
    }

    @Test
    fun alleOperationen_bleibenLueckenlosUndGueltig() {
        // Lückenlos ist der Plan per Aufbau (nur Startzeiten); hier zählt: keine doppelten Starts, Tag voll abgedeckt.
        listOf(
            resizeBoundary(plan, idxAt(6, 0), 6 * 60 + 10),
            ok(moveBlock(plan, idx("Uni"), 8 * 60 + 10)),
            ok(moveBlock(plan, idxAt(22, 0), 3 * 60)),
            ok(placeBlock(plan, sport, 7 * 60 + 10, 45)),
        ).forEach { p ->
            assertNull(p.show().toString(), validatePlan(p))
            assertEquals(DAY_MINUTES * 60, daySegments(p).sumOf { it.endSec - it.startSec })
        }
    }
}

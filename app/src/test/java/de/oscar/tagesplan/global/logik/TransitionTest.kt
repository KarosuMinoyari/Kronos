/* Unit-Tests zu Transition. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.logik.QuestFx.countValue
import de.oscar.tagesplan.global.logik.Transitions.SWAP_MS
import de.oscar.tagesplan.global.logik.Transitions.blockSwapProgress
import de.oscar.tagesplan.global.logik.Transitions.decodePerPhase
import de.oscar.tagesplan.global.logik.Transitions.encodePerPhase
import de.oscar.tagesplan.global.logik.Transitions.freshSwitch
import de.oscar.tagesplan.global.logik.Transitions.pickSwapStyle
import de.oscar.tagesplan.global.logik.Transitions.stripeProgress
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Transition; die Testnamen beschreiben den jeweiligen Fall. */
class TransitionTest {
    private val day = LocalDate.of(2026, 12, 14)
    private val gym = Quest("gym", "Gym", 30)

    @Test
    fun wertung_abhakenAbwaehlenAbhaken_zaehltNurEinmal() {
        val s0 = QuestState(points = 100)
        val on = s0.toggle(gym, day)
        assertEquals(130, on.points)
        val off = on.toggle(gym, day)
        assertEquals(100, off.points) // Abwählen zieht wieder ab
        assertFalse("gym" in off.doneOn(day))
        val again = off.toggle(gym, day)
        assertEquals(130, again.points) // nicht 160
        assertTrue("gym" in again.doneOn(day))
    }

    @Test
    fun wertung_neuerTagWiederOffen_alteGutschriftBleibt() {
        val on = QuestState(points = 0).toggle(gym, day)
        assertTrue(on.doneOn(day.plusDays(1)).isEmpty())
        assertEquals(60, on.toggle(gym, day.plusDays(1)).points)
    }

    @Test
    fun guthaben_zaehltBeimAbwaehlenZurueck() {
        assertEquals(130, countValue(130, 100, 0f))
        assertEquals(100, countValue(130, 100, 1f))
        val steps = (0..10).map { countValue(130, 100, it / 10f) }
        assertEquals(steps.sortedDescending(), steps) // nur abwärts
    }

    @Test
    fun blockwechsel_easeInOut_inSwapZeit() {
        assertEquals(0f, blockSwapProgress(0), 0f)
        assertEquals(0.5f, blockSwapProgress(SWAP_MS / 2), 1e-3f)
        assertEquals(1f, blockSwapProgress(SWAP_MS), 0f)
        assertTrue(SWAP_MS in 400..600)
    }

    @Test
    fun stil_phaseVorFestVorZufall() {
        val phase = mapOf("Schlafen" to SwapStyle.Circle)
        assertEquals(SwapStyle.Circle, pickSwapStyle(SwapStyle.Fade, phase, "Schlafen", 1))
        assertEquals(SwapStyle.Fade, pickSwapStyle(SwapStyle.Fade, phase, "Uni", 1))
        // Zufall: gleicher Wechsel → gleicher Stil; über viele Wechsel kommen alle vor
        assertEquals(pickSwapStyle(null, emptyMap(), "Uni", 42), pickSwapStyle(null, emptyMap(), "Uni", 42))
        val seen = (0L until 200L).map { pickSwapStyle(null, emptyMap(), "Uni", it) }.toSet()
        assertEquals(SwapStyle.entries.toSet(), seen)
    }

    @Test
    fun streifen_versetztUndAlleFertig() {
        assertEquals(0f, stripeProgress(0f, 0, 6), 0f)
        assertEquals(1f, stripeProgress(1f, 5, 6), 0f)
        assertTrue(stripeProgress(0.3f, 0, 6) > stripeProgress(0.3f, 5, 6))
        (0 until 6).forEach { assertEquals(1f, stripeProgress(1f, it, 6), 1e-4f) }
    }

    @Test
    fun phasen_speichernUndLaden() {
        val m = mapOf("Lernen" to SwapStyle.Wipe, "Schlafen" to SwapStyle.Circle)
        assertEquals(m, decodePerPhase(encodePerPhase(m)))
        assertEquals(mapOf("Uni" to SwapStyle.Zoom), decodePerPhase("Uni\tZoom\nKaputt\tGibtsNicht\nohneTab"))
        assertTrue(decodePerPhase(null).isEmpty())
    }

    @Test
    fun blockwechsel_nurBeimEchtenWechsel() {
        assertTrue(freshSwitch(LocalTime.of(13, 0), LocalTime.of(13, 0)))
        assertTrue(freshSwitch(LocalTime.of(13, 0), LocalTime.of(13, 1)))
        assertFalse(freshSwitch(LocalTime.of(13, 0), LocalTime.of(13, 20))) // App mitten im Block geöffnet
        assertTrue(freshSwitch(LocalTime.of(23, 59), LocalTime.of(0, 0))) // über Mitternacht
        assertFalse(freshSwitch(LocalTime.of(13, 1), LocalTime.of(13, 0)))
    }
}

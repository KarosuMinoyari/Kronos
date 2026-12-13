package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.Quest
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate
import java.time.LocalTime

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
    fun blockwechsel_nurBeimEchtenWechsel() {
        assertTrue(freshSwitch(LocalTime.of(13, 0), LocalTime.of(13, 0)))
        assertTrue(freshSwitch(LocalTime.of(13, 0), LocalTime.of(13, 1)))
        assertFalse(freshSwitch(LocalTime.of(13, 0), LocalTime.of(13, 20))) // App mitten im Block geöffnet
        assertTrue(freshSwitch(LocalTime.of(23, 59), LocalTime.of(0, 0))) // über Mitternacht
        assertFalse(freshSwitch(LocalTime.of(13, 1), LocalTime.of(13, 0)))
    }
}

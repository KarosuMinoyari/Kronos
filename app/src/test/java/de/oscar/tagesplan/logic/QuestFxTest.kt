package de.oscar.tagesplan.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class QuestFxTest {
    @Test
    fun guthaben_fliegendeMuenzeKommtErstBeiAnkunftDazu() {
        assertEquals(120, shownBalance(135, 15))
        assertEquals(135, shownBalance(135, 0))
    }

    @Test
    fun zaehlen_vonAltAufNeu_endetGenau() {
        assertEquals(120, countValue(120, 135, 0f))
        assertEquals(135, countValue(120, 135, 1f))
        assertEquals(135, countValue(120, 135, 1.5f))
        val mid = countValue(120, 135, 0.5f)
        assertTrue(mid in 121..134)
        // monoton steigend
        val steps = (0..20).map { countValue(120, 135, it / 20f) }
        assertEquals(steps.sorted(), steps)
    }

    @Test
    fun zaehlen_abwaerts() {
        assertEquals(10, countValue(30, 10, 1f))
        assertTrue(countValue(30, 10, 0.5f) in 11..29)
    }

    @Test
    fun einmaligeWertung_doppeltippenZaehltNurEinmal() {
        val gate = TapGate()
        assertTrue(gate.tryOpen("gym"))
        assertFalse(gate.tryOpen("gym")) // zweiter Tipp während der Animation
        assertTrue(gate.tryOpen("pushups")) // andere Quest unabhängig
        gate.close("gym")
        assertTrue(gate.tryOpen("gym")) // danach wieder (= Rücknahme möglich)
    }

    @Test
    fun balken_easeInOut_ueberlappend() {
        assertEquals(0f, barProgress(0, 0), 0f)
        assertEquals(1f, barProgress(0, FX_BAR_MS), 0f)
        assertEquals(0f, barProgress(1, FX_BAR_STAGGER_MS), 0f) // zweiter startet später
        assertEquals(1f, barProgress(2, 2 * FX_BAR_STAGGER_MS + FX_BAR_MS), 0f)
        // Ease-in-out: langsamer Anfang und langsames Ende, Mitte genau halb
        assertTrue(barProgress(0, FX_BAR_MS / 4) < 0.25f)
        assertTrue(barProgress(0, FX_BAR_MS * 3 / 4) > 0.75f)
        assertEquals(0.5f, barProgress(0, FX_BAR_MS / 2), 1e-4f)
        assertTrue(FX_ROW_MS < 1000) // knackig: unter einer Sekunde
        assertTrue(FX_BAR_STAGGER_MS < FX_BAR_MS) // Balken überlappen
        assertEquals(1f, barAlpha(0), 0f)
        assertEquals(0f, barAlpha(FX_ROW_MS), 0f)
    }

    @Test
    fun muenzBogen_startUndZiel_dazwischenHoeher() {
        val (sx, sy) = coinArc(100f, 800f, 300f, 50f, 0f, 120f)
        assertEquals(100f, sx, 0.01f); assertEquals(800f, sy, 0.01f)
        val (ex, ey) = coinArc(100f, 800f, 300f, 50f, 1f, 120f)
        assertEquals(300f, ex, 0.01f); assertEquals(50f, ey, 0.01f)
        val (_, my) = coinArc(100f, 800f, 300f, 50f, 0.9f, 120f)
        assertTrue(my < 800f)
    }
}

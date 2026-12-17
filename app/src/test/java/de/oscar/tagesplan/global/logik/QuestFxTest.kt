/* Unit-Tests zu QuestFx. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.QuestFx.FX_BAR_MS
import de.oscar.tagesplan.global.logik.QuestFx.FX_BAR_STAGGER_MS
import de.oscar.tagesplan.global.logik.QuestFx.FX_FADE_MS
import de.oscar.tagesplan.global.logik.QuestFx.FX_ROW_MS
import de.oscar.tagesplan.global.logik.QuestFx.barAlpha
import de.oscar.tagesplan.global.logik.QuestFx.barProgress
import de.oscar.tagesplan.global.logik.QuestFx.barTipInRow
import de.oscar.tagesplan.global.logik.QuestFx.coinArc
import de.oscar.tagesplan.global.logik.QuestFx.countValue
import de.oscar.tagesplan.global.logik.QuestFx.shownBalance
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu QuestFx; die Testnamen beschreiben den jeweiligen Fall. */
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
    fun balken_laufen_von_rand_zu_rand_und_fuellen_ganz() {
        // Hochformat und gedreht (Querformat): Zeile 28 px vom Rand, Spitze 25 px.
        listOf(1080f to 28f, 2400f to 28f, 720f to 50f).forEach { (screen, rowLeft) ->
            val tip = 25f
            // Start: Spitze am linken Bildschirmrand (in Zeilen-Koordinaten links von der Zeile).
            assertEquals(-rowLeft, barTipInRow(0f, rowLeft, screen, tip), 1e-3f)
            // Ende: Spitze eine Spitzenbreite hinter dem rechten Rand, der Balken davor bis zum Rand ganz gefüllt.
            val end = barTipInRow(1f, rowLeft, screen, tip)
            assertEquals(screen - rowLeft + tip, end, 1e-3f)
            assertEquals(screen - rowLeft, end - tip, 1e-3f)
        }
        // Alle drei Balken sind vor dem Ausblenden ganz durchgelaufen (gleiche Dauer wie bisher).
        val fadeStart = FX_ROW_MS - FX_FADE_MS
        (0..2).forEach { assertEquals(1f, barProgress(it, fadeStart), 0f) }
        assertEquals(800L, FX_ROW_MS)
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

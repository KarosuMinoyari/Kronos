/* Unit-Tests zu FrameLevel. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.Frames
import de.oscar.tagesplan.global.daten.ShopItems
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_INNER_DP
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_MAX_LEVEL
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_RING_ALPHAS
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_RING_GAP_DP
import de.oscar.tagesplan.global.logik.FrameLevels.frameDepthDp
import de.oscar.tagesplan.global.logik.FrameLevels.frameLevelLabel
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_UPGRADE_PRICES
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu FrameLevel; die Testnamen beschreiben den jeweiligen Fall. */
class FrameLevelTest {
    private val bevel = Frames.first { it.id == "frame_bevel" }

    @Test fun upgradeCostsPointsLikeEffectsAndStays() {
        val shop = ShopState(owned = setOf(bevel.id))
        val (s2, q2) = shop.upgradeFrame(bevel, QuestState(points = 500))!!
        assertEquals(2, s2.frameLevelOf(bevel.id))
        assertEquals(500 - EFFECT_UPGRADE_PRICES[0], q2.points)
        val (s3, q3) = s2.upgradeFrame(bevel, q2)!!
        assertEquals(FRAME_MAX_LEVEL, s3.frameLevelOf(bevel.id))
        assertEquals(q2.points - EFFECT_UPGRADE_PRICES[1], q3.points)
        assertNull(s3.upgradeFrame(bevel, q3)) // stärkste Stufe
        assertNull(shop.upgradeFrame(bevel, QuestState(points = 10))) // zu wenig Punkte
        assertNull(ShopState().upgradeFrame(bevel, QuestState(points = 500))) // nicht gekauft
        assertNull(ShopState().upgradeFrame(ShopItems.first { it.id == "color_white" }, QuestState(points = 500)))
        // Der Gratis-Rahmen lässt sich auch upgraden.
        assertEquals(2, ShopState().upgradeFrame(Frames.first(), QuestState(points = 500))!!.first.frameLevelOf(Frames.first().id))
    }

    @Test fun ringsStaggerInwardAndGetFainter() {
        assertEquals(FRAME_MAX_LEVEL, FRAME_RING_ALPHAS.size)
        FRAME_RING_ALPHAS.zipWithNext { a, b -> assertTrue(b < a) }
        assertTrue(FRAME_RING_GAP_DP > FRAME_INNER_DP) // Abstand: Rahmen überlappen sich nicht
        assertTrue(frameDepthDp(1) < frameDepthDp(2) && frameDepthDp(2) < frameDepthDp(3))
        assertTrue(frameDepthDp(3) <= 20f) // Rand der Karte, Inhalt bleibt frei
        assertEquals("Stufe 1: ein Rahmen", frameLevelLabel(1))
        assertEquals("Stufe 3: drei Rahmen", frameLevelLabel(3))
    }
}

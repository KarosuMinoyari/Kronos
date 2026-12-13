package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.DefaultFrameId
import de.oscar.tagesplan.data.Frames
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class ShopStateTest {
    private val free = Frames.first { it.id == DefaultFrameId }
    private val bevel = Frames.first { it.id == "frame_bevel" } // 40 P

    @Test
    fun kaufZiehtPunkteAb() {
        val (shop, quests) = ShopState().buy(bevel, QuestState(points = 50))!!
        assertEquals(10, quests.points)
        assertTrue(shop.owns(bevel))
    }

    @Test
    fun zuWenigPunkte_keinKauf() {
        assertNull(ShopState().buy(bevel, QuestState(points = 39)))
    }

    @Test
    fun schonGekauft_keinZweiterKauf() {
        val (shop, quests) = ShopState().buy(bevel, QuestState(points = 100))!!
        assertNull(shop.buy(bevel, quests))
        assertNull(ShopState().buy(free, QuestState(points = 100)))
    }

    @Test
    fun auswahlNurGekaufterRahmen() {
        assertEquals(DefaultFrameId, ShopState().select(bevel).frame)
        val (shop, _) = ShopState().buy(bevel, QuestState(points = 40))!!
        assertEquals("frame_bevel", shop.select(bevel).frame)
        assertEquals(bevel, shop.select(bevel).frameItem)
    }

    @Test
    fun unbekannterRahmen_faelltAufGratisZurueck() {
        assertEquals(free, ShopState(frame = "gibt_es_nicht").frameItem)
        assertEquals(free, ShopState(frame = "frame_prism").frameItem) // nicht gekauft
    }
}

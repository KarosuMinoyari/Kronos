package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.DefaultFrameId
import de.oscar.tagesplan.data.Frames
import de.oscar.tagesplan.data.RetiredItems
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

    @Test
    fun winkelGekauftUndGewaehlt_erstattetUndAufGratisZurueck() {
        val old = ShopState(owned = setOf("frame_bracket", "frame_bevel"), frame = "frame_bracket")
        val (shop, quests) = old.withoutRetired(QuestState(points = 5))
        assertEquals(85, quests.points)
        assertEquals(setOf("frame_bevel"), shop.owned)
        assertEquals(DefaultFrameId, shop.frame)
        // Zweiter Aufruf (nächster App-Start) erstattet nicht noch einmal.
        val (again, q2) = shop.withoutRetired(quests)
        assertEquals(shop, again)
        assertEquals(85, q2.points)
    }

    @Test
    fun ohneEntfernteArtikel_bleibtAllesGleich() {
        val (shop, _) = ShopState().buy(bevel, QuestState(points = 40))!!
        val chosen = shop.select(bevel)
        val (after, quests) = chosen.withoutRetired(QuestState(points = 7))
        assertEquals(chosen, after)
        assertEquals(7, quests.points)
    }

    @Test
    fun stufen_eindeutig_teurerVonStufeZuStufe_prismaNichtMehrOben() {
        assertEquals(Frames.size, Frames.map { it.id }.toSet().size)
        assertTrue(Frames.zipWithNext().all { (a, b) -> a.price < b.price })
        assertTrue(Frames.none { it.id in RetiredItems })
        val prism = Frames.indexOfFirst { it.id == "frame_prism" }
        assertEquals(listOf("Gegenlauf", "Funken", "Spektrum", "Hologramm"), Frames.drop(prism + 1).map { it.name })
    }

    @Test
    fun hoechsteStufe_kaufenUndWaehlen() {
        val holo = Frames.last()
        assertNull(ShopState().buy(holo, QuestState(points = holo.price - 1)))
        val (shop, quests) = ShopState().buy(holo, QuestState(points = holo.price))!!
        assertEquals(0, quests.points)
        assertEquals(holo, shop.select(holo).frameItem)
    }
}

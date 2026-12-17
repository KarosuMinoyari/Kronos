/* Unit-Tests zu ShopState. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.Backgrounds
import de.oscar.tagesplan.global.daten.CardColors
import de.oscar.tagesplan.global.daten.DefaultBackgroundId
import de.oscar.tagesplan.global.daten.DefaultColorId
import de.oscar.tagesplan.global.daten.DefaultFrameId
import de.oscar.tagesplan.global.daten.Frames
import de.oscar.tagesplan.global.daten.RetiredItems
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.global.ui.CardPaintIds
import de.oscar.tagesplan.global.ui.cardPaint
import de.oscar.tagesplan.global.ui.theme.BlockColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu ShopState; die Testnamen beschreiben den jeweiligen Fall. */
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


    private val cyan = CardColors.first { it.id == DefaultColorId }
    private val violet = CardColors.first { it.id == "color_violet" }
    private val rainbow = CardColors.first { it.id == "grad_rainbow" }

    @Test
    fun farbe_standardIstCyanUndGratis() {
        assertEquals(0, cyan.price)
        assertEquals(cyan, ShopState().colorItem)
        assertEquals(BlockColors.Cyan, cardPaint(ShopState().colorItem.id).accent)
    }

    @Test
    fun farbe_kaufenZiehtPunkteAb_auswahlNurGekauft() {
        assertEquals(DefaultColorId, ShopState().select(violet).color) // nicht gekauft
        assertNull(ShopState().buy(violet, QuestState(points = violet.price - 1)))
        val (shop, quests) = ShopState().buy(violet, QuestState(points = 100))!!
        assertEquals(100 - violet.price, quests.points)
        val chosen = shop.select(violet)
        assertEquals(violet, chosen.colorItem)
        assertEquals(shop.frame, chosen.frame) // Farbwahl lässt den Rahmen in Ruhe
    }

    @Test
    fun farbe_unbekannteOderUngekaufteIdFaelltAufStandardZurueck() {
        assertEquals(cyan, ShopState(color = "gibt_es_nicht").colorItem)
        assertEquals(cyan, ShopState(color = "grad_rainbow").colorItem)
        assertEquals(BlockColors.Cyan, cardPaint("gibt_es_nicht").accent)
    }

    @Test
    fun farben_jedeHatFarbton_einfarbigGuenstiger_regenbogenAmTeuersten() {
        assertEquals(CardColors.map { it.id }.toSet(), CardPaintIds)
        val (gradients, solids) = CardColors.partition { cardPaint(it.id).isGradient }
        assertTrue(solids.size >= 5 && gradients.size >= 6)
        assertTrue(solids.maxOf { it.price } < gradients.minOf { it.price })
        assertEquals(rainbow, CardColors.maxBy { it.price })
        assertEquals(1, CardColors.count { it.price == rainbow.price })
    }


    @Test
    fun hintergrund_gratisStandard_kaufUndAuswahl_rueckfall() {
        val plain = Backgrounds.first { it.id == DefaultBackgroundId }
        val rain = Backgrounds.first { it.id == "bg_rain" }
        assertEquals(0, plain.price)
        assertEquals(plain, ShopState().backgroundItem)
        assertEquals(plain, ShopState(background = "bg_rain").backgroundItem) // nicht gekauft
        assertEquals(plain, ShopState(background = "gibt_es_nicht").backgroundItem)
        assertNull(ShopState().buy(rain, QuestState(points = rain.price - 1)))
        val (shop, quests) = ShopState().buy(rain, QuestState(points = rain.price + 5))!!
        assertEquals(5, quests.points)
        val chosen = shop.select(rain)
        assertEquals(rain, chosen.backgroundItem)
        assertEquals(shop.frame, chosen.frame)
        assertEquals(shop.color, chosen.color)
    }

    @Test
    fun hintergruende_teurerVonStufeZuStufe() {
        assertTrue(Backgrounds.size >= 5)
        assertTrue(Backgrounds.zipWithNext().all { (a, b) -> a.price < b.price })
    }
}

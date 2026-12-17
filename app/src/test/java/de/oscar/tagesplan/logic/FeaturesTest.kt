package de.oscar.tagesplan.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class FeaturesTest {
    private val all = AppTab.entries.toList()

    @Test
    fun standard_allesAn_kartenSchalterWieBisherAus() {
        val f = Features()
        Feature.entries.filter { it != Feature.LockCard && it != Feature.Map }.forEach { assertTrue(it.name, f.isOn(it)) }
        assertFalse(f.isOn(Feature.LockCard))
        assertFalse(f.isOn(Feature.Map)) // braucht den Standort, daher erst auf Wunsch
        assertEquals(all - AppTab.Karte, visibleTabs(f))
        assertEquals(all, visibleTabs(f.with(Feature.Map, true)))
        assertTrue(f.breakfastRepeats)
    }

    @Test
    fun ohneEintrag_giltStandard_gespeichertGehtVor() {
        assertEquals(Features(), Features.of { null })
        val f = Features.of { if (it == Feature.Shop) false else if (it == Feature.LockCard) true else null }
        assertFalse(f.isOn(Feature.Shop))
        assertTrue(f.isOn(Feature.LockCard))
        assertTrue(f.isOn(Feature.Quests))
    }

    @Test
    fun tabs_folgenDenSchaltern_reihenfolgeBleibt() {
        val f = Features().with(Feature.Calendar, false).with(Feature.Shop, false)
        assertEquals(listOf(AppTab.Heute, AppTab.Quests, AppTab.Kueche), visibleTabs(f))
        val none = Feature.entries.fold(Features()) { acc, x -> acc.with(x, false) }
        assertEquals(listOf(AppTab.Heute), visibleTabs(none)) // Heute bleibt immer
        assertEquals(all, visibleTabs(none.with(Feature.Calendar, true).with(Feature.Quests, true).with(Feature.Kitchen, true).with(Feature.Shop, true).with(Feature.Map, true)))
    }

    @Test
    fun abgeschalteterTab_faelltAufHeute() {
        val noKitchen = Features().with(Feature.Kitchen, false)
        assertEquals(AppTab.Heute, keepTab(AppTab.Kueche, noKitchen))
        assertEquals(AppTab.Quests, keepTab(AppTab.Quests, noKitchen))
        assertEquals(AppTab.Heute, keepTab(AppTab.Heute, Feature.entries.fold(Features()) { acc, x -> acc.with(x, false) }))
    }

    @Test
    fun snacksNurMitKueche_wiederholungNurMitKueche() {
        val noKitchen = Features().with(Feature.Kitchen, false)
        assertFalse(noKitchen.isOn(Feature.Snacks))
        assertFalse(noKitchen.breakfastRepeats)
        // Snack-Schalter selbst bleibt gespeichert: Küche wieder an → Snacks wieder da.
        assertTrue(noKitchen.with(Feature.Kitchen, true).isOn(Feature.Snacks))
        assertFalse(Features().with(Feature.Snacks, false).isOn(Feature.Snacks))
        assertTrue(Features().with(Feature.Snacks, false).isOn(Feature.Kitchen))
    }

    @Test
    fun ausUndWiederAn_ergibtDenAltenStand() {
        val f = Features()
        Feature.entries.forEach { assertEquals(it.name, f, f.with(it, false).with(it, f.isOn(it))) }
    }
}

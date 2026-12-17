/* Unit-Tests zu den abschaltbaren Funktionen. */
package de.oscar.tagesplan.app

import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.logik.Features
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Features und den sichtbaren Tabs. */
class FeaturesTest {
    private val all = Tab.entries.toList()

    @Test
    fun standard_allesAn_kartenSchalterWieBisherAus() {
        val f = Features()
        Feature.entries.filter { it != Feature.LockCard }.forEach { assertTrue(it.name, f.isOn(it)) }
        assertFalse(f.isOn(Feature.LockCard))
        assertEquals(all, visibleTabs(f))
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
        assertEquals(listOf(Tab.Heute, Tab.Quests, Tab.Kueche), visibleTabs(f))
        val none = Feature.entries.fold(Features()) { acc, x -> acc.with(x, false) }
        assertEquals(listOf(Tab.Heute), visibleTabs(none)) // Heute bleibt immer
        assertEquals(all, visibleTabs(none.with(Feature.Calendar, true).with(Feature.Quests, true).with(Feature.Kitchen, true).with(Feature.Shop, true)))
    }

    @Test
    fun abgeschalteterTab_faelltAufHeute() {
        val noKitchen = Features().with(Feature.Kitchen, false)
        assertEquals(Tab.Heute, keepTab(Tab.Kueche, noKitchen))
        assertEquals(Tab.Quests, keepTab(Tab.Quests, noKitchen))
        assertEquals(Tab.Heute, keepTab(Tab.Heute, Feature.entries.fold(Features()) { acc, x -> acc.with(x, false) }))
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

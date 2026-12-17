/* Unit-Tests zu DayRating. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.ShopCategory
import de.oscar.tagesplan.global.daten.ShopItems
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_MAX_LEVEL
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_OFF
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_RENT_PRICE
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_UPGRADE_PRICES
import de.oscar.tagesplan.global.logik.LockEffects.effectLevelLabel
import de.oscar.tagesplan.global.logik.LockEffects.rentDaysLeft
import de.oscar.tagesplan.global.logik.RatingRules.RATING_BLOCKS_MAX
import de.oscar.tagesplan.global.logik.RatingRules.RATING_CATCH_UP_DAYS
import de.oscar.tagesplan.global.logik.RatingRules.RATING_QUEST_BONUS_MAX
import de.oscar.tagesplan.global.logik.RatingRules.RATING_RHYTHM_MAX
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.global.logik.RatingRules.daysToRate
import de.oscar.tagesplan.global.logik.RatingRules.gradeFor
import de.oscar.tagesplan.global.logik.RatingRules.isoWeek
import de.oscar.tagesplan.global.logik.RatingRules.rateDay
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu DayRating; die Testnamen beschreiben den jeweiligen Fall. */
class DayRatingTest {
    private val perfect = DayInput(minutesLate = 0, sleepScreenMinutes = 0, blocksTotal = 2, blocksDone = 2)


    @Test fun weightsAddUpAndQuestsAreOnlyBonus() {
        assertEquals(100, RATING_RHYTHM_MAX + RATING_BLOCKS_MAX + RATING_QUEST_BONUS_MAX)
        val r = rateDay(perfect)
        assertEquals(55, r.rhythm)
        assertEquals(30, r.blocks)
        assertEquals(0, r.bonus)
        assertEquals(85, r.total) // ohne Quests höchstens 85
        assertEquals(100, rateDay(perfect.copy(questsDone = 9)).total) // Bonus gedeckelt bei 15
        assertEquals(10, rateDay(perfect.copy(questsDone = 2)).bonus)
        assertEquals(0, rateDay(perfect.copy(questsDone = -3)).bonus) // nie Abzug
    }

    @Test fun rhythmFollowsWakeAndSleep() {
        assertEquals(55, rateDay(perfect.copy(minutesLate = 15)).rhythm)
        // Halb verspätet (0,5) und 30 Min Bildschirm (0,5): Mittel 0,5.
        assertEquals(28, rateDay(perfect.copy(minutesLate = 20, sleepScreenMinutes = 30)).rhythm)
        assertEquals(0, rateDay(perfect.copy(minutesLate = 45, sleepScreenMinutes = 90)).rhythm)
        // Nur das Aufstehen bekannt: zählt allein.
        assertEquals(55, rateDay(DayInput(minutesLate = 0, blocksTotal = 1)).rhythm)
    }

    @Test fun unknownRhythmUsesBlockShare() {
        val r = rateDay(DayInput(blocksTotal = 4, blocksDone = 2))
        assertFalse(r.rhythmMeasured)
        assertEquals(28, r.rhythm)
        assertEquals(15, r.blocks)
        assertEquals(0, rateDay(DayInput()).total) // nichts erfasst = nichts geschafft
    }

    @Test fun gradesAndThreshold() {
        assertEquals(Grade.S, gradeFor(90))
        assertEquals(Grade.A, gradeFor(89))
        assertEquals(Grade.A, gradeFor(80))
        assertEquals(Grade.B, gradeFor(70))
        assertEquals(Grade.C, gradeFor(69))
        assertTrue(rateDay(perfect).passed)
        assertFalse(rateDay(perfect.copy(blocksDone = 0, minutesLate = 45)).passed)
    }


    private val monday = LocalDate.of(2026, 12, 14)

    @Test fun streakGrowsAndResets() {
        val s = Streak().after(monday, 70).after(monday.plusDays(1), 85)
        assertEquals(2, s.count)
        assertEquals(monday.plusDays(1), s.lastRated)
        // Erster schwacher Tag der Woche: Schonfall, Streak bleibt (steigt aber nicht).
        val graced = s.after(monday.plusDays(2), 40)
        assertEquals(2, graced.count)
        assertEquals(isoWeek(monday), graced.graceWeek)
        // Zweiter schwacher Tag in derselben Woche: zurück auf 0.
        assertEquals(0, graced.after(monday.plusDays(3), 69).count)
    }

    @Test fun graceAgainNextWeek() {
        val s = Streak(count = 5, graceWeek = isoWeek(monday)).after(monday.plusDays(6), 10) // Sonntag, gleiche Woche
        assertEquals(0, s.count)
        val nextWeek = Streak(count = 5, graceWeek = isoWeek(monday)).after(monday.plusDays(7), 10) // Montag danach
        assertEquals(5, nextWeek.count)
        assertEquals(isoWeek(monday.plusDays(7)), nextWeek.graceWeek)
    }

    @Test fun noGraceWithoutStreak() {
        val s = Streak().after(monday, 10)
        assertEquals(0, s.count)
        assertNull(s.graceWeek) // Schonfall nicht für nichts verbraucht
    }

    @Test fun catchUpRatesYesterdayAndMissedDays() {
        val today = monday.plusDays(3)
        assertEquals(listOf(monday.plusDays(2)), daysToRate(null, today)) // erstes Mal: nur gestern
        assertEquals(listOf(monday.plusDays(1), monday.plusDays(2)), daysToRate(monday, today)) // App erst heute Morgen offen
        assertTrue(daysToRate(monday.plusDays(2), today).isEmpty()) // schon bewertet
        assertEquals(RATING_CATCH_UP_DAYS, daysToRate(monday.minusYears(1), today).size)
    }


    private val frost = ShopItems.first { it.id == LockEffect.Frost.id }

    @Test fun effectItemsExistInShop() {
        assertEquals(LockEffect.entries.map { it.id }, ShopItems.filter { it.category == ShopCategory.Effect }.map { it.id })
    }

    @Test fun purchaseActivatesForThreeDaysAndExpires() {
        val (shop, quests) = ShopState().buy(frost, QuestState(points = 100), monday)!!
        assertEquals(100 - EFFECT_RENT_PRICE, quests.points)
        assertEquals(monday.plusDays(3), shop.effectUntil[frost.id])
        assertEquals(LockEffect.Frost.id, shop.effectChoice)
        assertEquals(LockEffect.Frost, shop.activeEffect(monday))
        assertEquals(LockEffect.Frost, shop.activeEffect(monday.plusDays(2)))
        assertNull(shop.activeEffect(monday.plusDays(3))) // abgelaufen
        assertEquals(3, rentDaysLeft(shop.effectUntil[frost.id], monday))
        assertEquals(0, rentDaysLeft(shop.effectUntil[frost.id], monday.plusDays(5)))
    }

    @Test fun buyingAgainExtendsAndNeverOwnsForever() {
        val (once, q1) = ShopState().buy(frost, QuestState(points = 100), monday)!!
        val (twice, _) = once.buy(frost, q1, monday.plusDays(1))!!
        assertEquals(monday.plusDays(6), twice.effectUntil[frost.id])
        assertFalse(twice.owns(frost))
        // Abgelaufen und neu gekauft: ab dem Kauftag.
        val (later, _) = once.buy(frost, q1, monday.plusDays(10))!!
        assertEquals(monday.plusDays(13), later.effectUntil[frost.id])
        assertNull(ShopState().buy(frost, QuestState(points = EFFECT_RENT_PRICE - 1), monday))
    }

    @Test fun streakNoLongerUnlocksEffects() {
        // Ohne Kauf nie ein Effekt, egal wie lang die Streak ist (seit 1.31.0 nur noch Shop).
        assertNull(ShopState().activeEffect(monday))
        assertEquals("fx_flames", LockEffect.Waves.id) // alte Flammen-Käufe gehören zu Wellen
        val until = mapOf(LockEffect.Frost.id to monday.plusDays(3), LockEffect.Glitch.id to monday.plusDays(1))
        val shop = ShopState(effectUntil = until, effectLevel = mapOf(LockEffect.Frost.id to 3))
        assertEquals(LockEffect.Glitch, shop.activeEffect(monday)) // Automatisch: letzter laufender
        assertEquals(LockEffect.Frost, shop.activeEffect(monday.plusDays(1)))
        assertNull(shop.copy(effectChoice = EFFECT_OFF).activeEffect(monday))
        assertEquals(LockEffect.Frost, shop.copy(effectChoice = LockEffect.Frost.id).activeEffect(monday))
        assertNull(shop.copy(effectChoice = LockEffect.Flames.id).activeEffect(monday)) // gewählt, aber nicht gekauft
        assertEquals(3, shop.effectLevelOf(LockEffect.Frost)) // gekaufte Stufen bleiben
    }

    @Test fun levelLabelsNameLayers() {
        assertEquals("Stufe 1: eine Schicht", effectLevelLabel(LockEffect.Waves, 1))
        assertEquals("Stufe 3: drei Schichten", effectLevelLabel(LockEffect.Frost, 3))
        assertEquals("Stufe 2: zwei Schichten", effectLevelLabel(LockEffect.Flames, 2))
        assertEquals("Stufe 3: vier Pulse", effectLevelLabel(LockEffect.Lightning, 3))
        assertEquals("Stufe 2", effectLevelLabel(LockEffect.Glitch, 2))
    }

    @Test fun upgradeCostsPointsAndNeedsAvailableEffect() {
        val shop = ShopState(effectUntil = mapOf(LockEffect.Frost.id to monday.plusDays(3)))
        assertNull(shop.upgrade(LockEffect.Flames, QuestState(points = 1000), today = monday)) // nicht frei
        val (s2, q2) = shop.upgrade(LockEffect.Frost, QuestState(points = 1000), today = monday)!!
        assertEquals(2, s2.effectLevelOf(LockEffect.Frost))
        assertEquals(1000 - EFFECT_UPGRADE_PRICES[0], q2.points)
        val (s3, _) = s2.upgrade(LockEffect.Frost, q2, today = monday)!!
        assertEquals(EFFECT_MAX_LEVEL, s3.effectLevelOf(LockEffect.Frost))
        assertNull(s3.upgrade(LockEffect.Frost, q2, today = monday)) // schon stärkste Stufe
        assertNull(shop.upgrade(LockEffect.Frost, QuestState(points = 10), today = monday)) // zu wenig Punkte
    }
}

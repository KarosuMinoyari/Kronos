package de.oscar.tagesplan.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test
import java.time.LocalDate

class DailyQuestsTest {
    private val today = LocalDate.of(2026, 12, 16)
    private val everything = DailyNeed.entries.toSet()

    @Test fun twoPerTierSameForTheSameDay() {
        val a = drawDaily(today, everything)
        assertEquals(6, a.size)
        assertEquals(listOf(DailyTier.Easy, DailyTier.Easy, DailyTier.Medium, DailyTier.Medium, DailyTier.Hard, DailyTier.Hard), a.map { it.tier })
        assertEquals(a, drawDaily(today, everything))
        assertEquals(6, a.map { it.id }.toSet().size)
        assertNotEquals(a, drawDaily(today.plusDays(1), everything))
    }

    @Test fun onlyWhatIsPossibleToday() {
        // Ohne Wecker, Küche, Blöcke, Aufgaben: nur Quests ohne Voraussetzung, und es reicht trotzdem für 2 je Stufe.
        repeat(30) { d ->
            val q = drawDaily(today.plusDays(d.toLong()), emptySet())
            assertEquals(6, q.size)
            assertTrue(q.all { it.needs.isEmpty() && !it.auto })
        }
    }

    @Test fun avoidsRecentQuestsWhenPossible() {
        val first = drawDaily(today, everything)
        val next = drawDaily(today.plusDays(1), everything, recent = first.map { it.id }.toSet())
        assertTrue(next.none { it in first })
        // Zu wenige ohne Voraussetzung: dann dürfen kürzlich gezogene wiederkommen, aber nie doppelt am Tag.
        val tight = drawDaily(today, emptySet(), recent = DailyPool.map { it.id }.toSet())
        assertEquals(6, tight.map { it.id }.toSet().size)
    }

    @Test fun rerollKeepsTierAndAvoidsDuplicates() {
        val q = drawDaily(today, everything)
        val r = rerollDaily(q, 4, today, everything)!!
        assertEquals(DailyTier.Hard, r[4].tier)
        assertNotEquals(q[4], r[4])
        assertEquals(q.filterIndexed { i, _ -> i != 4 }, r.filterIndexed { i, _ -> i != 4 })
        assertEquals(6, r.map { it.id }.toSet().size)
    }

    @Test fun autoQuestsAndBonusFollowTheDay() {
        val meals = DailyPool.first { it.key == "meals" }
        val gym = DailyPool.first { it.key == "gym" }
        val daily = listOf(meals, gym)
        var s = syncDaily(QuestState(), today, daily, DayFacts(meals = 3))
        assertTrue(meals.id in s.doneOn(today))
        assertFalse(DAILY_BONUS_ID in s.doneOn(today))
        s = s.toggle(gym.quest, today)
        s = syncDaily(s, today, daily, DayFacts(meals = 3))
        assertTrue(DAILY_BONUS_ID in s.doneOn(today))
        val before = s.points
        // Mahlzeit zurückgenommen: Quest und Bonus wieder weg, von Hand abgehakte bleibt.
        s = syncDaily(s, today, daily, DayFacts(meals = 2))
        assertEquals(before - meals.tier.xp - DAILY_ALL_BONUS, s.points)
        assertEquals(setOf(gym.id), s.doneOn(today))
        // Nichts geändert: gleicher Stand.
        assertEquals(s, syncDaily(s, today, daily, DayFacts(meals = 2)))
    }

    @Test fun checks() {
        assertTrue(DailyCheck.OnTime.met(DayFacts(minutesLate = WAKE_FULL_MINUTES)))
        assertFalse(DailyCheck.OnTime.met(DayFacts(minutesLate = WAKE_FULL_MINUTES + 1)))
        assertFalse(DailyCheck.OnTime.met(DayFacts()))
        assertFalse(DailyCheck.AllBlocks.met(DayFacts(blocksDone = 0, blocksTotal = 0)))
        assertTrue(DailyCheck.AllBlocks.met(DayFacts(blocksDone = 2, blocksTotal = 2)))
        assertTrue(DailyCheck.OwnBudgetFull.met(DayFacts(ownXp = OWN_DAILY_BUDGET)))
        assertTrue(countsAsQuest("daily:gym"))
        assertTrue(countsAsQuest("gym")) // vor 1.46.0
        assertFalse(countsAsQuest(DAILY_BONUS_ID))
        assertFalse(countsAsQuest("todo:breakfast"))
    }

    @Test fun poolKeysAreUnique() {
        assertEquals(DailyPool.size, DailyPool.map { it.key }.toSet().size)
        DailyTier.entries.forEach { t -> assertTrue(DailyPool.count { it.tier == t && it.needs.isEmpty() } >= DAILY_PER_TIER * 2) }
    }
}

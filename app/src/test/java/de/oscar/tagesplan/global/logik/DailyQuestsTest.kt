/* Unit-Tests zu DailyQuests. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.alarm.Alarm.next
import de.oscar.tagesplan.alarm.ScreenLog.on
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.logik.DailyRules.countsAsQuest
import de.oscar.tagesplan.global.logik.DailyRules.dailyQuest
import de.oscar.tagesplan.global.logik.DailyRules.drawDaily
import de.oscar.tagesplan.global.logik.DailyRules.met
import de.oscar.tagesplan.global.logik.DailyRules.rerollDaily
import de.oscar.tagesplan.global.logik.DailyRules.syncDaily
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_FULL_MINUTES
import de.oscar.tagesplan.kueche.daten.TextReader.read
import de.oscar.tagesplan.kueche.logik.Ingredients.key
import de.oscar.tagesplan.kueche.logik.Pantry.cook
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu DailyQuests; die Testnamen beschreiben den jeweiligen Fall. */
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
        val next = drawDaily(today.plusDays(1), everything, last = first.associate { it.id to today })
        assertTrue(next.none { q -> first.any { it.id == q.id } })
        // Alles kürzlich gezogen: dann dürfen sie wiederkommen, aber nie doppelt am Tag.
        val tight = drawDaily(today, emptySet(), last = DailyPool.associate { it.id to today.minusDays(1) })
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
        assertTrue(met(DailyCheck.OnTime, DayFacts(minutesLate = WAKE_FULL_MINUTES)))
        assertFalse(met(DailyCheck.OnTime, DayFacts(minutesLate = WAKE_FULL_MINUTES + 1)))
        assertFalse(met(DailyCheck.OnTime, DayFacts()))
        assertFalse(met(DailyCheck.AllBlocks, DayFacts(blocksDone = 0, blocksTotal = 0)))
        assertTrue(met(DailyCheck.AllBlocks, DayFacts(blocksDone = 2, blocksTotal = 2)))
        assertTrue(met(DailyCheck.OwnBudgetFull, DayFacts(ownXp = OWN_DAILY_BUDGET)))
        assertTrue(countsAsQuest("daily:gym"))
        assertTrue(countsAsQuest("gym")) // vor 1.46.0
        assertFalse(countsAsQuest(DAILY_BONUS_ID))
        assertFalse(countsAsQuest("todo:breakfast"))
    }

    @Test fun poolKeysAreUnique() {
        assertEquals(DailyPool.size, DailyPool.map { it.key }.toSet().size)
        DailyTier.entries.forEach { t -> assertTrue(DailyPool.count { it.tier == t && it.needs.isEmpty() && !it.retired } >= DAILY_PER_TIER * 4) }
        // Die früheren Extra-Quests bleiben im Pool (gespeicherte IDs).
        listOf("gym", "pushups", "walk", "read", "tidy", "cold").forEach { assertTrue(dailyQuest("daily:$it") != null) }
        assertTrue(DAILY_HISTORY_DAYS >= DailyPool.maxOf { it.cooldown })
    }

    @Test fun retiredQuestsAreNeverDrawnButStillFound() {
        val retired = DailyPool.filter { it.retired }.map { it.id }.toSet()
        assertTrue("laundry und gym ausgemustert", retired.containsAll(setOf("daily:laundry", "daily:gym")))
        repeat(200) { d ->
            val q = drawDaily(today.plusDays(d.toLong()), everything)
            assertTrue(q.none { it.id in retired })
            DailyTier.entries.forEach { t -> rerollDaily(q, DailyTier.entries.indexOf(t) * 2, today.plusDays(d.toLong()), everything)?.let { r -> assertTrue(r.none { it.id in retired }) } }
        }
        assertEquals("Ins Gym gehen", dailyQuest("daily:gym")?.title)
    }

    @Test fun cooldownKeepsRareQuestsAway() {
        // „message“ (7 Tage) wurde vor 6 Tagen gezogen: bleibt weg, obwohl genug andere da sind; nach 7 Tagen wieder möglich.
        repeat(100) { d ->
            val day = today.plusDays(d.toLong())
            val q = drawDaily(day, everything, last = mapOf("daily:message" to day.minusDays(6), "daily:call" to day.minusDays(1)))
            assertTrue(q.none { it.key == "message" || it.key == "call" })
        }
        assertTrue((0 until 200).any { d ->
            val day = today.plusDays(d.toLong())
            drawDaily(day, everything, last = mapOf("daily:message" to day.minusDays(7))).any { it.key == "message" }
        })
    }

    @Test fun atMostOnePerGroupADay() {
        repeat(300) { d ->
            val day = today.plusDays(d.toLong())
            val q = drawDaily(day, everything)
            val groups = q.mapNotNull { it.group }
            assertEquals("Tag $day: $q", groups.size, groups.toSet().size)
            (0 until q.size).forEach { i ->
                val r = rerollDaily(q, i, day, everything) ?: return@forEach
                val g = r.mapNotNull { it.group }
                assertEquals(g.size, g.toSet().size)
            }
        }
    }

    @Test fun cookCountsByItselfOnlyWithKitchen() {
        val cook = DailyPool.first { it.key == "cook" }
        assertTrue(cook.needs.isEmpty())
        assertTrue(cook.on(setOf(DailyNeed.Kitchen)).auto)
        assertFalse(cook.on(emptySet()).auto)
        assertEquals(cook.id, cook.on(emptySet()).id)
        // Ohne Küche kann „Selbst kochen“ kommen, dann von Hand; „Alle drei Mahlzeiten“ nie.
        val noKitchen = (0 until 200).flatMap { drawDaily(today.plusDays(it.toLong()), emptySet()) }
        assertTrue(noKitchen.any { it.key == "cook" })
        assertTrue(noKitchen.filter { it.key == "cook" }.none { it.auto })
        assertTrue(noKitchen.none { it.key == "meals" || it.key == "breakfast" })
        // Von Hand abgehakt bleibt es, auch wenn die App kein Kochen kennt.
        var s = QuestState().toggle(cook.on(emptySet()).quest, today)
        s = syncDaily(s, today, listOf(cook.on(emptySet())), DayFacts())
        assertTrue(cook.id in s.doneOn(today))
    }

    @Test fun everyCategoryHasQuestsOnEveryTier() {
        DailyCategory.entries.forEach { c ->
            DailyTier.entries.forEach { t ->
                assertTrue("$c/$t", DailyPool.any { it.category == c && it.tier == t && !it.retired && it.needs.isEmpty() })
            }
        }
    }

    @Test fun drawMixesCategories() {
        val days = 300
        val spread = (0 until days).map { d -> drawDaily(today.plusDays(d.toLong()), everything).map { it.category }.toSet().size }
        assertTrue("Mittel ${spread.average()}", spread.average() >= 4.0)
        assertTrue(spread.all { it >= 3 })
        // Alle Kategorien kommen vor.
        val seen = (0 until days).flatMap { d -> drawDaily(today.plusDays(d.toLong()), emptySet()).map { it.category } }.toSet()
        assertEquals(DailyCategory.entries.toSet(), seen)
    }
}

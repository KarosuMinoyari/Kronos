/* Unit-Tests zu Xp. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.XpRules.rankOf
import de.oscar.tagesplan.alarm.Alarm.next
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.logik.QuestRules.blockQuest
import de.oscar.tagesplan.global.logik.XpRules.catchUpLeft
import de.oscar.tagesplan.global.logik.XpRules.decodeAwards
import de.oscar.tagesplan.global.logik.XpRules.encodeAwards
import de.oscar.tagesplan.global.logik.XpRules.levelFor
import de.oscar.tagesplan.global.logik.XpRules.seasonOf
import de.oscar.tagesplan.global.logik.XpRules.seasonResult
import de.oscar.tagesplan.global.logik.XpRules.seasonXp
import de.oscar.tagesplan.global.logik.XpRules.trimmed
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit-Tests zu Xp; die Testnamen beschreiben den jeweiligen Fall. */
class XpTest {
    // Mi 16.12.2026, Saison 13 läuft seit Mo 07.12.
    private val today = LocalDate.of(2026, 12, 16)
    private fun own(id: String, xp: Int) = Quest(id, id, xp, kind = XpKind.Own)
    private fun long(id: String, xp: Int) = Quest(id, id, xp, kind = XpKind.Long)

    /** Stand ohne Rückenwind: an jedem Saisontag vor [day] schon etwas verdient. */
    private fun active(day: LocalDate = today): QuestState {
        val start = seasonOf(day).start
        val awards = generateSequence(start) { it.plusDays(1) }.takeWhile { it.isBefore(day) }.map { Award("x", it, XpKind.Auto, 1) }.toList()
        return QuestState(awards = awards)
    }

    @Test fun refundIsExactlyWhatWasPaid() {
        // Früher: Wert nach dem Abhaken ändern, dann zurücknehmen → Punkte aus dem Nichts. Jetzt zählt das Gezahlte.
        val paid = active().toggle(own("todo:a", 20), today)
        assertEquals(20, paid.points)
        val back = paid.toggle(own("todo:a", 0), today)
        assertEquals(0, back.points)
        assertEquals(paid.xp - 20, back.xp)
        assertEquals(emptySet<String>(), back.doneOn(today))
    }

    @Test fun ownTasksShareTheDailyBudget() {
        var s = active()
        (1..7).forEach { s = s.pay(own("t$it", 20), today) }
        assertEquals(140, s.points)
        assertEquals(10, s.payable(own("t8", 20), today))
        s = s.pay(own("t8", 20), today)
        assertEquals(150, s.points)
        assertEquals(0, s.payable(own("t9", 10), today))
        // Rücknahme gibt das Budget frei; ein neuer Tag hat wieder volles Budget.
        s = s.unpay(own("t1", 20), today)
        assertEquals(20, s.payable(own("t9", 20), today))
        assertEquals(OWN_DAILY_BUDGET, s.payable(own("t9", 999), today.plusDays(1)).coerceAtMost(OWN_DAILY_BUDGET))
        // Auto und Tagesquests haben kein Budget.
        assertEquals(40, s.payable(Quest("daily:gym", "Gym", 40, kind = XpKind.Daily), today))
    }

    @Test fun longTasksShareAWeeklyBudgetAndRefundLater() {
        var s = active()
        s = s.pay(long("long:a@1", 60), today).pay(long("long:b@1", 60), today.plusDays(1))
        repeat(3) { s = s.pay(long("long:c$it", 60), today.plusDays(2)) }
        assertEquals(300, s.points)
        assertEquals(0, s.payable(long("long:d", 60), today.plusDays(4))) // Sonntag 20.12., gleiche Woche
        assertEquals(60, s.payable(long("long:d", 60), today.plusDays(5))) // Montag: neue Woche
        // Rücknahme an einem späteren Tag trifft die Gutschrift vom Mittwoch.
        s = s.unpay(long("long:a@1", 60), today.plusDays(3))
        assertEquals(240, s.points)
    }

    @Test fun catchUpDoublesXpAfterMissedDaysButNotPoints() {
        // Nichts seit Saisonbeginn (9 Tage verpasst): 300 Rückenwind.
        assertEquals(CATCH_UP_MAX, catchUpLeft(emptyList(), today))
        var s = QuestState().pay(Quest("daily:gym", "Gym", 40, kind = XpKind.Daily), today)
        assertEquals(40, s.points)
        assertEquals(80, s.xp)
        repeat(10) { s = s.pay(Quest("daily:q$it", "Q", 40, kind = XpKind.Daily), today) }
        assertEquals(0, catchUpLeft(s.awards, today))
        assertEquals(440, s.points)
        assertEquals(440 + 300, s.xp)
        // Danach zwei Tage weg: wieder 200.
        assertEquals(200, catchUpLeft(s.awards, today.plusDays(3)))
        // Wer jeden Tag da war, hat keinen.
        assertEquals(0, catchUpLeft(active().awards, today))
    }

    @Test fun seasonsRanksAndLevels() {
        assertEquals(Season(1, SEASON_EPOCH), seasonOf(SEASON_EPOCH))
        assertEquals(LocalDate.of(2026, 12, 7), seasonOf(today).start)
        assertEquals(LocalDate.of(2027, 1, 3), seasonOf(today).end)
        assertEquals(19, seasonOf(today).daysLeft(today))
        assertEquals(seasonOf(today).number + 1, seasonOf(LocalDate.of(2027, 1, 4)).number)
        assertEquals(Rank.Bronze, rankOf(1499))
        assertEquals(Rank.Silver, rankOf(1500))
        assertEquals(Rank.Diamond, rankOf(20000))
        assertNull(Rank.Diamond.next)
        assertEquals(XpLevel(1, 499, 500), levelFor(499))
        assertEquals(XpLevel(2, 0, 600), levelFor(500))
        assertEquals(XpLevel(3, 50, 700), levelFor(1150))
        val season = seasonOf(today)
        val awards = listOf(Award("a", season.start, XpKind.Auto, 100, 50), Award("b", season.start.plusDays(8), XpKind.Auto, 400), Award("c", season.start.minusDays(1), XpKind.Auto, 999))
        assertEquals(550, seasonXp(awards, season))
        assertEquals(SeasonResult(season.number, 550, 400), seasonResult(awards, season))
    }

    @Test fun awardsSurviveStorage() {
        val awards = listOf(Award("block:13:50:Lernen", today, XpKind.Own, 20, 20), Award("long:x@2026-12-14", today, XpKind.Long, 60))
        assertEquals(awards, decodeAwards(encodeAwards(awards)))
        assertEquals(emptyList<Award>(), decodeAwards("kaputt"))
        assertEquals(1, trimmed(awards + Award("alt", today.minusDays(AWARD_KEEP_DAYS + 1), XpKind.Auto, 1), today).size - 1)
    }

    @Test fun blocksPayByLevel() {
        assertEquals(20, blockQuest(de.oscar.tagesplan.global.daten.PlanBlock("Lernen", java.time.LocalTime.of(13, 50), points = 999)).points)
        assertEquals(15, blockQuest(de.oscar.tagesplan.global.daten.PlanBlock("Lesen", java.time.LocalTime.of(20, 0), points = 12)).points)
        assertEquals(0, blockQuest(de.oscar.tagesplan.global.daten.PlanBlock("Frei", java.time.LocalTime.of(20, 0))).points)
        assertEquals(XpKind.Own, blockQuest(de.oscar.tagesplan.global.daten.PlanBlock("Lernen", java.time.LocalTime.of(13, 50), points = 20)).kind)
    }
}

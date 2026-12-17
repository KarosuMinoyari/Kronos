/* Unit-Tests zu BackdropStreak. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.Backdrops.BG_AURORA_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_GLOW_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_GRID_BAND_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_LAYERS
import de.oscar.tagesplan.global.logik.Backdrops.BG_LEVEL2_STREAK
import de.oscar.tagesplan.global.logik.Backdrops.BG_LEVEL3_STREAK
import de.oscar.tagesplan.global.logik.Backdrops.BG_MAX_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_PARTICLE_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_PREVIEW_SWIPE_DP
import de.oscar.tagesplan.global.logik.Backdrops.BG_RAIN_ALPHA
import de.oscar.tagesplan.global.logik.Backdrops.BG_STRENGTHS
import de.oscar.tagesplan.global.logik.Backdrops.backdropAlpha
import de.oscar.tagesplan.global.logik.Backdrops.backdropLayers
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevel
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevelStreak
import de.oscar.tagesplan.global.logik.Backdrops.previewLevelAfterSwipe
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.quests.logik.StreakData.RATING_GRAPH_DAYS
import de.oscar.tagesplan.quests.logik.StreakData.STREAK_VIEW_WEEKS
import de.oscar.tagesplan.quests.logik.StreakData.ratingSeries
import de.oscar.tagesplan.quests.logik.StreakData.streakCalendar
import java.time.DayOfWeek
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu BackdropLevel; die Testnamen beschreiben den jeweiligen Fall. */
class BackdropLevelTest {
    @Test fun levelFollowsCurrentStreak() {
        assertEquals(1, backgroundLevel(0))
        assertEquals(1, backgroundLevel(BG_LEVEL2_STREAK - 1))
        assertEquals(2, backgroundLevel(BG_LEVEL2_STREAK))
        assertEquals(2, backgroundLevel(BG_LEVEL3_STREAK - 1))
        assertEquals(3, backgroundLevel(BG_LEVEL3_STREAK))
        assertEquals(3, backgroundLevel(400))
        assertEquals(7, BG_LEVEL2_STREAK)
        assertEquals(21, BG_LEVEL3_STREAK)
        assertEquals(BG_LEVEL3_STREAK, backgroundLevelStreak(3))
        assertEquals(0, backgroundLevelStreak(1))
    }

    @Test fun streakBreakDropsLevelGraceKeepsIt() {
        val monday = LocalDate.of(2026, 12, 14)
        var s = Streak(count = 21, lastRated = monday.minusDays(1))
        assertEquals(3, backgroundLevel(s.count))
        s = s.after(monday, 50) // Schonfall dieser Woche
        assertEquals(3, backgroundLevel(s.count))
        s = s.after(monday.plusDays(1), 50) // abgerissen
        assertEquals(1, backgroundLevel(s.count))
    }

    @Test fun eachLevelAddsLayerSizeCountAlpha() {
        (1..3).forEach { assertEquals(it, backdropLayers(it).size) }
        BG_STRENGTHS.zipWithNext { a, b -> assertTrue(b.alpha > a.alpha && b.size > a.size && b.count > a.count) }
        assertEquals(BG_LAYERS.size, BG_LAYERS.map { it.seed }.toSet().size)
        // Deckkraft steigt je Stufe, bleibt aber gedeckelt (Text lesbar).
        listOf(BG_RAIN_ALPHA, BG_PARTICLE_ALPHA, BG_GRID_BAND_ALPHA, BG_AURORA_ALPHA, BG_GLOW_ALPHA).forEach { base ->
            assertTrue(backdropAlpha(base, 1, BG_LAYERS[0]) < backdropAlpha(base, 3, BG_LAYERS[0]) || backdropAlpha(base, 3, BG_LAYERS[0]) == BG_MAX_ALPHA)
            (1..3).forEach { l -> BG_LAYERS.forEach { assertTrue(backdropAlpha(base, l, it) <= BG_MAX_ALPHA) } }
        }
        assertTrue(BG_MAX_ALPHA <= 0.6f)
    }

    @Test fun swipeChangesPreviewLevelWithinBounds() {
        assertEquals(2, previewLevelAfterSwipe(1, -BG_PREVIEW_SWIPE_DP)) // nach links: höher
        assertEquals(1, previewLevelAfterSwipe(2, BG_PREVIEW_SWIPE_DP))
        assertEquals(2, previewLevelAfterSwipe(2, BG_PREVIEW_SWIPE_DP - 1)) // zu kurz
        assertEquals(3, previewLevelAfterSwipe(3, -500f))
        assertEquals(1, previewLevelAfterSwipe(1, 500f))
    }

    @Test fun moreVisibleThanBefore() {
        // Bis 1.30.0: Regen 0,05–0,13, Partikel 0,10–0,25, Raster-Streifen 0,2, Aurora 0,10, Verlauf 0,10.
        assertTrue(BG_RAIN_ALPHA > 0.13f && BG_PARTICLE_ALPHA > 0.25f && BG_GRID_BAND_ALPHA > 0.2f && BG_AURORA_ALPHA > 0.1f && BG_GLOW_ALPHA > 0.1f)
    }
}

/** Unit-Tests zu StreakView; die Testnamen beschreiben den jeweiligen Fall. */
class StreakViewTest {
    private val today = LocalDate.of(2026, 12, 17) // Donnerstag

    @Test fun calendarLightsFlameFromGradeB() {
        val ratings = mapOf(today.minusDays(1) to 70, today.minusDays(2) to 69, today.minusDays(3) to 95)
        val weeks = streakCalendar(today, ratings)
        assertEquals(STREAK_VIEW_WEEKS, weeks.size)
        weeks.forEach { assertEquals(7, it.size) }
        assertEquals(DayOfWeek.MONDAY, weeks.first().first().day.dayOfWeek)
        val days = weeks.flatten().associateBy { it.day }
        assertTrue(days.getValue(today.minusDays(1)).lit) // genau 70 = Note B
        assertFalse(days.getValue(today.minusDays(2)).lit)
        assertTrue(days.getValue(today.minusDays(2)).rated)
        assertTrue(days.getValue(today.minusDays(3)).lit)
        assertFalse(days.getValue(today.minusDays(4)).rated)
        assertTrue(days.getValue(today).future)
        assertTrue(days.getValue(today.plusDays(3)).future) // Sonntag dieser Woche
        assertEquals(today.with(DayOfWeek.SUNDAY), weeks.last().last().day)
    }

    @Test fun seriesCoversLastThirtyDaysUntilYesterday() {
        val ratings = mapOf(today.minusDays(1) to 80, today.minusDays(30) to 40, today.minusDays(31) to 99, today to 10)
        val s = ratingSeries(today, ratings)
        assertEquals(RATING_GRAPH_DAYS, s.size)
        assertEquals(40, s.first())
        assertEquals(80, s.last())
        assertNull(s[1])
        assertFalse(99 in s) // älter als 30 Tage
        assertFalse(10 in s) // heute ist noch nicht bewertet
    }
}

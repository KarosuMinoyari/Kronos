/* Unit-Tests zu SnackBudget. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.kueche.logik.MealCosts.monthCosts
import de.oscar.tagesplan.kueche.logik.OverviewStats.mealAverage
import de.oscar.tagesplan.kueche.logik.OverviewStats.weekRecap
import de.oscar.tagesplan.kueche.logik.SnackBudget.DEFAULT_BUDGET_CENTS
import de.oscar.tagesplan.kueche.logik.SnackBudget.SNACK_KEEP_DAYS
import de.oscar.tagesplan.kueche.logik.SnackBudget.budgetForecast
import de.oscar.tagesplan.kueche.logik.SnackBudget.budgetReached
import de.oscar.tagesplan.kueche.logik.SnackBudget.budgetStatus
import de.oscar.tagesplan.kueche.logik.SnackBudget.decodeSnacks
import de.oscar.tagesplan.kueche.logik.SnackBudget.encodeSnacks
import de.oscar.tagesplan.kueche.logik.SnackBudget.monthSpend
import de.oscar.tagesplan.kueche.logik.SnackBudget.monthSpent
import de.oscar.tagesplan.kueche.logik.SnackBudget.pruneSnacks
import de.oscar.tagesplan.kueche.logik.SnackBudget.recentSnacks
import de.oscar.tagesplan.kueche.logik.SnackBudget.snackCents
import de.oscar.tagesplan.kueche.logik.SnackBudget.snackKcal
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu SnackBudget; die Testnamen beschreiben den jeweiligen Fall. */
class SnackBudgetTest {
    private val day = LocalDate.of(2026, 12, 10)
    private fun snack(id: Long, d: LocalDate, kcal: Int, cents: Int) = Snack(id, d, kcal, cents)
    private fun record(d: LocalDate, away: Boolean, cents: Int?, meal: Meal = Meal.Lunch) = MealRecord(d, meal, away, cents)

    @Test fun snackSumsPerDayAndRange() {
        val snacks = listOf(snack(1, day, 200, 150), snack(2, day, 120, 0), snack(3, day.minusDays(1), 300, 250))
        assertEquals(320, snackKcal(snacks, day))
        assertEquals(150, snackCents(snacks, day, day))
        assertEquals(400, snackCents(snacks, day.minusDays(1), day))
        assertEquals(0, snackKcal(emptyList(), day))
    }

    @Test fun snackCodecKeepsTimeAndEditedAndReadsOldLines() {
        val s = Snack(7, day, 250, 120, LocalTime.of(15, 30), edited = true)
        assertEquals(listOf(s, Snack(8, day, 10, 0)), decodeSnacks(encodeSnacks(listOf(s, Snack(8, day, 10, 0)))))
        // Altes Format ohne Uhrzeit und Markierung, kaputte Zeilen fallen weg.
        assertEquals(listOf(Snack(1, day, 100, 50)), decodeSnacks("1|$day|100|50\nmüll"))
    }

    @Test fun quickPicksAreTheLatestDistinctOnes() {
        val snacks = listOf(snack(1, day, 200, 100), snack(2, day, 300, 0), snack(3, day, 200, 100), snack(4, day, 50, 20))
        assertEquals(listOf(4L, 3L, 2L), recentSnacks(snacks, 3).map { it.id })
        assertEquals(3, recentSnacks(snacks, 5).size) // 200/100 zählt nur einmal
    }

    @Test fun oldSnacksAreDropped() {
        val old = snack(1, day.minusDays(SNACK_KEEP_DAYS + 1), 1, 1)
        assertEquals(listOf(snack(2, day, 1, 1)), pruneSnacks(listOf(old, snack(2, day, 1, 1)), day))
    }

    @Test fun monthSpendSplitsCookedAwaySnacksAndIgnoresOtherMonths() {
        val records = listOf(
            record(day, false, 300), record(day.minusDays(2), true, 1200), record(day, true, null),
            record(day.plusDays(1), true, 999), // nach „heute“
            record(LocalDate.of(2026, 11, 30), true, 5000), // anderer Monat
        )
        val snacks = listOf(snack(1, day, 100, 150), snack(2, LocalDate.of(2026, 11, 29), 100, 700))
        val spend = monthSpend(records, snacks, day)
        assertEquals(MonthSpend(300, 1200, 150), spend)
        assertEquals(1650, spend.total)
        assertEquals(1650, monthSpent(records, snacks, day))
    }

    @Test fun forecastScalesToTheEndOfTheMonth() {
        assertEquals(31000, budgetForecast(10000, LocalDate.of(2026, 12, 10)))
        assertEquals(0, budgetForecast(0, day))
    }

    @Test fun budgetStatusShowsLeftOverrunAndForecast() {
        val ok = budgetStatus(MonthSpend(10000, 5000, 1000), DEFAULT_BUDGET_CENTS, day)
        assertEquals(29000, ok.left)
        assertEquals(16000 * 31 / 10, ok.forecast) // 160 € in 10 Tagen
        assertTrue(ok.share < 1f)
        val over = budgetStatus(MonthSpend(30000, 20000, 1000), DEFAULT_BUDGET_CENTS, day)
        assertEquals(-6000, over.left)
        // Letzter Tag des Monats: keine Hochrechnung mehr.
        assertNull(budgetStatus(MonthSpend(1, 1, 1), DEFAULT_BUDGET_CENTS, LocalDate.of(2026, 12, 31)).forecast)
        assertEquals(0f, budgetStatus(MonthSpend(1, 1, 1), 0, day).share, 0f)
    }

    @Test fun alertComesAtEightyPercent() {
        assertEquals(45000, DEFAULT_BUDGET_CENTS)
        assertFalse(budgetReached(35999, 45000))
        assertTrue(budgetReached(36000, 45000))
        assertFalse(budgetReached(1000, 0)) // ohne Budget nie
    }

    @Test fun recapShowsSnacksAsOwnLineNotInMealAverages() {
        val monday = LocalDate.of(2026, 12, 14)
        val records = listOf(record(monday, true, 800), record(monday.plusDays(1), false, 300, Meal.Dinner))
        val snacks = listOf(snack(1, monday.plusDays(2), 100, 250), snack(2, monday.plusDays(8), 100, 999))
        val recap = weekRecap(records, monday, 30, snacks)
        assertEquals(250, recap.snacks)
        assertEquals(800, recap.away)
        assertEquals(300, recap.cooked)
        assertEquals(MealAverage(null, 800), mealAverage(records, Meal.Lunch, monday.plusDays(6), 30).let { MealAverage(it.kcal, it.cents) })
    }

    @Test fun monthCostsIncludeSnackOnlyMonths() {
        val months = monthCosts(listOf(record(day, true, 450)), listOf(snack(1, day, 1, 50), snack(2, LocalDate.of(2026, 11, 3), 1, 70)))
        assertEquals(MonthCost(java.time.YearMonth.of(2026, 12), 450, 0, 0, 50), months[0])
        assertEquals(70, months[1].total)
    }
}

/* Unit-Tests zu History. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.kueche.logik.MealLog.formatDay
import de.oscar.tagesplan.kueche.logik.MealLog.historyRows
import de.oscar.tagesplan.kueche.logik.MealLog.parseDay
import de.oscar.tagesplan.kueche.logik.MealLog.recook
import de.oscar.tagesplan.kueche.logik.MealLog.removeCooked
import de.oscar.tagesplan.kueche.logik.OverviewStats.weekRecap
import de.oscar.tagesplan.kueche.logik.SnackBudget.monthSpent
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu History; die Testnamen beschreiben den jeweiligen Fall. */
class HistoryTest {
    private val day = LocalDate.of(2026, 12, 14)
    private fun pantry(vararg i: Ingredient) = i.toList()
    private fun noodles(a: Double) = Ingredient("Nudeln", a, "g")

    @Test fun rowsAreNewestFirstAcrossMealsAndSnacks() {
        val records = listOf(
            MealRecord(day, Meal.Lunch, true, 800, time = LocalTime.of(12, 40)),
            MealRecord(day, Meal.Dinner, false, 300, dish = "Pasta"),
            MealRecord(day.minusDays(1), Meal.Breakfast, false, 100),
        )
        val snacks = listOf(Snack(1, day, 150, 100, LocalTime.of(16, 0), edited = true))
        val rows = historyRows(records, snacks)
        assertEquals(listOf("Abendessen", "Snack", "Mittagessen", "Frühstück"), rows.map { it.kind })
        assertTrue(rows[1].edited)
        assertEquals("Pasta", rows[0].detail)
    }

    @Test fun recookGivesBackTheOldAmountAndTakesTheNewOne() {
        val r = recook(pantry(noodles(300.0)), listOf(noodles(200.0)), listOf(noodles(100.0)))
        assertEquals(300.0 + 200.0 - 100.0, r.pantry.single().amount!!, 1e-9)
        assertEquals(100.0, r.used.single().amount!!, 1e-9)
    }

    @Test fun recookNeverGoesBelowZeroAndReportsWhatWasReallyTaken() {
        // Es waren nur noch 50 g da: zurückgebucht 50, neu verlangt 400 → Vorrat 0, abgezogen nur 100.
        val r = recook(pantry(noodles(50.0)), listOf(noodles(50.0)), listOf(noodles(400.0)))
        assertEquals(0.0, r.pantry.single().amount!!, 1e-9)
        assertEquals(100.0, r.used.single().amount!!, 1e-9)
    }

    @Test fun recookWithoutNewAmountsOnlyRestores() {
        val r = recook(pantry(noodles(10.0)), listOf(noodles(90.0)), null)
        assertEquals(100.0, r.pantry.single().amount!!, 1e-9)
        assertTrue(r.used.isEmpty())
        // Nachtrag ohne alte Menge: nur abziehen.
        assertEquals(60.0, recook(pantry(noodles(100.0)), emptyList(), listOf(noodles(40.0))).pantry.single().amount!!, 1e-9)
    }

    @Test fun removingCookedEntryTakesOnlyTheFirstMatch() {
        val a = CookedMeal(day, "Pasta", listOf(noodles(100.0)))
        val b = CookedMeal(day, "Pasta", listOf(noodles(200.0)))
        assertEquals(listOf(b), removeCooked(listOf(a, b), day, "Pasta"))
        assertEquals(listOf(a, b), removeCooked(listOf(a, b), day, "Reis"))
    }

    @Test fun editedRecordsFlowIntoRecapAndBudget() {
        val monday = LocalDate.of(2026, 12, 14)
        val old = MealRecord(monday, Meal.Lunch, true, 800)
        val cooked = MealRecord(monday.plusDays(1), Meal.Lunch, false, 250)
        val before = listOf(old, cooked)
        // Der Preis wird nachträglich auf 1000 korrigiert und die gekochte Mahlzeit gelöscht.
        val after = listOf(old.copy(cents = 1000, edited = true))
        assertEquals(800, weekRecap(before, monday, 30).away)
        assertEquals(1000, weekRecap(after, monday, 30).away)
        assertEquals(0, weekRecap(after, monday, 30).cooked)
        assertEquals(1050, monthSpent(before, emptyList(), monday.plusDays(6)))
        assertEquals(1000, monthSpent(after, emptyList(), monday.plusDays(6)))
        // Auch eine abgeschlossene Woche rechnet sich neu: Recap einer früheren Woche, geändert nach Monaten.
        val past = listOf(MealRecord(monday.minusWeeks(5), Meal.Dinner, true, 900))
        assertEquals(900, weekRecap(past, monday.minusWeeks(5), 30).away)
        assertEquals(1500, weekRecap(listOf(past[0].copy(cents = 1500)), monday.minusWeeks(5), 30).away)
        assertFalse(past[0].edited)
    }

    @Test fun datesParseStrictly() {
        assertEquals(LocalDate.of(2026, 12, 5), parseDay("5.12.2026"))
        assertEquals(LocalDate.of(2026, 12, 5), parseDay("05.12.26"))
        assertEquals(null, parseDay("31.02.2026"))
        assertEquals(null, parseDay("heute"))
        assertEquals("05.12.2026", formatDay(LocalDate.of(2026, 12, 5)))
    }
}

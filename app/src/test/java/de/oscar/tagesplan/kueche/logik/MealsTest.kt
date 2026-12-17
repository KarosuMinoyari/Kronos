/* Unit-Tests zu Meals. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.global.logik.WakeRules.SNOOZE_MINUTES
import de.oscar.tagesplan.kueche.logik.MealCosts.deducted
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealCosts.mealCost
import de.oscar.tagesplan.kueche.logik.MealCosts.monthCosts
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.MealCosts.priceKey
import de.oscar.tagesplan.kueche.logik.MealCosts.stapleShare
import de.oscar.tagesplan.kueche.logik.MealCosts.unitPrice
import de.oscar.tagesplan.kueche.logik.MealTimes.mealBlock
import de.oscar.tagesplan.kueche.logik.MealTimes.mealOf
import de.oscar.tagesplan.kueche.logik.MealTimes.mealOpen
import de.oscar.tagesplan.kueche.logik.MealTimes.mealWindow
import de.oscar.tagesplan.kueche.logik.MealTimes.slideChoice
import de.oscar.tagesplan.kueche.logik.Pantry.cook
import de.oscar.tagesplan.kueche.logik.ReceiptParser.parseReceipt
import de.oscar.tagesplan.kueche.logik.ReceiptParser.receiptText
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Meals; die Testnamen beschreiben den jeweiligen Fall. */
class MealsTest {
    private fun open(meal: Meal, h: Int, m: Int) = mealOpen(DefaultPlan, meal, null, LocalTime.of(h, m))

    @Test fun mealsHangOnTheFoodBlocks() {
        assertEquals("Aufstehen und Frühstück", mealBlock(DefaultPlan, Meal.Breakfast)?.first?.title)
        assertEquals("Mensa", mealBlock(DefaultPlan, Meal.Lunch)?.first?.title)
        assertEquals("Kochen und Abendessen", mealBlock(DefaultPlan, Meal.Dinner)?.first?.title)
        assertNull(mealOf(DefaultPlan.first { it.title == "Lernen" }))
    }

    @Test fun buttonBufferIs15InTheMorningAnd30Otherwise() {
        // Frühstück 05:45–06:00
        assertFalse(open(Meal.Breakfast, 5, 29))
        assertTrue(open(Meal.Breakfast, 5, 30))
        assertTrue(open(Meal.Breakfast, 6, 15))
        assertFalse(open(Meal.Breakfast, 6, 16))
        // Mensa 13:00–13:30
        assertFalse(open(Meal.Lunch, 12, 29))
        assertTrue(open(Meal.Lunch, 12, 30))
        assertTrue(open(Meal.Lunch, 14, 0))
        assertFalse(open(Meal.Lunch, 14, 1))
        // Ohne Essens-Block gilt die To-do-Uhrzeit, ohne beides nie.
        assertTrue(mealOpen(emptyList(), Meal.Dinner, LocalTime.of(19, 0), LocalTime.of(18, 30)))
        assertFalse(mealOpen(emptyList(), Meal.Dinner, null, LocalTime.of(18, 30)))
    }

    @Test fun sliderOnlyCommitsAtTheEdges() {
        assertNull(slideChoice(0f))
        assertNull(slideChoice(-0.9f))
        assertNull(slideChoice(0.9f))
        assertEquals(false, slideChoice(-1f)) // oben: selber kochen
        assertEquals(true, slideChoice(1f)) // unten: auswärts
    }

    @Test fun unknownPricesAreNotZero() {
        val prices = mapOf(priceKey("Nudeln", "g") to unitPrice(Ingredient("Nudeln", 500.0, "g"), 100))
        val cost = mealCost(listOf(Ingredient("nudeln", 0.25, "kg"), Ingredient("Salz"), Ingredient("Pesto", 1.0, "Glas")), prices)
        assertEquals(50, cost.cents)
        assertEquals(listOf("Salz", "Pesto"), cost.unknown)
        assertNull(mealCost(listOf(Ingredient("Pesto", 1.0)), prices).cents)
    }

    @Test fun euroInput() {
        assertEquals(350, parseCents("3,5"))
        assertEquals(300, parseCents("3"))
        assertEquals(300, parseCents("3,"))
        assertNull(parseCents(""))
        assertNull(parseCents("3,555"))
        assertEquals("3,05 €", formatEuro(305))
    }

    @Test fun receiptLinesAreSuggestions() {
        val lines = parseReceipt("500 g Nudeln 1,29\nMilch 0.99 € A\nBrot\n\nSUMME 2,28")
        assertEquals(
            listOf(
                ReceiptLine(Ingredient("Nudeln", 500.0, "g"), 129),
                ReceiptLine(Ingredient("Milch"), 99),
                ReceiptLine(Ingredient("Brot"), null),
            ),
            lines,
        )
    }

    @Test fun cardsAreCountedAndOnlyConfirmedOnesAccepted() {
        val lines = parseReceipt("500 g Nudeln 1,29\nMilch 0,99\nBrot")
        var review = ReceiptReview(lines)
        assertEquals("1 von 3", review.counter)
        assertTrue(review.accepted.isEmpty())
        review = review.accept(lines[0]).discard()
        assertEquals("3 von 3", review.counter)
        assertEquals(listOf(lines[2]), review.remaining)
        review = review.accept(lines[2].copy(cents = 200))
        assertNull(review.current)
        assertEquals(2, review.accepted.size)
        assertEquals(1, review.discarded)
        // Abbrechen schreibt den Rest so zurück, dass er wieder gleich gelesen wird.
        assertEquals(lines, parseReceipt(lines.joinToString("\n", transform = ::receiptText)))
    }

    @Test fun mealWindowsForTheOptions() {
        assertEquals(LocalTime.of(5, 30) to LocalTime.of(6, 15), mealWindow(DefaultPlan, Meal.Breakfast, null))
        assertEquals(LocalTime.of(18, 0) to LocalTime.of(19, 0), mealWindow(emptyList(), Meal.Dinner, LocalTime.of(18, 30)))
        assertNull(mealWindow(emptyList(), Meal.Dinner, null))
    }

    @Test fun stapleBarAndPageOrder() {
        val rice = Ingredient("Reis", 250.0, "g", staple = true, minimum = 500.0)
        assertEquals(0.5f, stapleShare(rice)!!, 1e-6f)
        assertEquals(1f, stapleShare(rice.copy(stock = Stock.Plenty))!!, 0f)
        assertEquals(0f, stapleShare(rice.copy(stock = Stock.Empty))!!, 0f)
        assertNull(stapleShare(rice.copy(staple = false)))
        assertEquals(listOf("Übersicht", "Rezepte", "Vorrat"), KitchenPage.entries.map { it.label })
    }

    @Test fun monthsSplitAwayAndCooked() {
        val day = LocalDate.of(2026, 12, 3)
        val months = monthCosts(
            listOf(
                MealRecord(day, Meal.Lunch, true, 450),
                MealRecord(day, Meal.Dinner, false, 200, unknown = 1),
                MealRecord(day, Meal.Breakfast, true, null),
                MealRecord(day.minusMonths(1), Meal.Lunch, true, 300),
            ),
        )
        assertEquals(MonthCost(YearMonth.of(2026, 12), 450, 200, 2), months[0])
        assertEquals(300, months[1].total)
    }

    @Test fun deductedIsWhatReallyLeftThePantry() {
        val before = listOf(Ingredient("Reis", 100.0, "g"), Ingredient("Salz"))
        val after = cook(before, listOf(Ingredient("Reis", 250.0, "g")))
        assertEquals(listOf(Ingredient("Reis", 100.0, "g")), deducted(before, after))
    }

    @Test fun alarmRepeatsEveryFiveMinutes() = assertEquals(5L, SNOOZE_MINUTES)
}

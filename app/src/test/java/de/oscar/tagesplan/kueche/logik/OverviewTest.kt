/* Unit-Tests zu Overview. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.kueche.logik.KitchenCodec.decodePantry
import de.oscar.tagesplan.kueche.logik.KitchenCodec.encodePantry
import de.oscar.tagesplan.kueche.logik.MealCosts.mealCost
import de.oscar.tagesplan.kueche.logik.MealCosts.priceKey
import de.oscar.tagesplan.kueche.logik.NutritionRules.kcalOf
import de.oscar.tagesplan.kueche.logik.NutritionRules.parseNutritionTable
import de.oscar.tagesplan.kueche.logik.NutritionRules.weekShares
import de.oscar.tagesplan.kueche.logik.OverviewStats.calendarWeekShares
import de.oscar.tagesplan.kueche.logik.OverviewStats.mealAverage
import de.oscar.tagesplan.kueche.logik.OverviewStats.nextRecap
import de.oscar.tagesplan.kueche.logik.OverviewStats.priceAmount
import de.oscar.tagesplan.kueche.logik.OverviewStats.priceLabel
import de.oscar.tagesplan.kueche.logik.OverviewStats.shortageText
import de.oscar.tagesplan.kueche.logik.OverviewStats.shortages
import de.oscar.tagesplan.kueche.logik.OverviewStats.weekRecap
import java.io.File
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit-Tests zu Overview; die Testnamen beschreiben den jeweiligen Fall. */
class OverviewTest {
    private val table = parseNutritionTable(File("src/main/res/raw/naehrwerte.csv").readText())
    private val monday = LocalDate.of(2026, 12, 14)
    private fun record(day: LocalDate, meal: Meal, away: Boolean, cents: Int?, unknown: Int = 0, kcal: Int? = null) =
        MealRecord(day, meal, away, cents, unknown, kcal = kcal)

    @Test fun savingsUseWeekAwayPriceThenOlderOne() {
        val records = listOf(
            record(monday, Meal.Lunch, true, 800),
            record(monday.plusDays(1), Meal.Lunch, true, 600),
            record(monday.plusDays(2), Meal.Lunch, false, 250),
            record(monday.minusDays(10), Meal.Dinner, true, 1200), // Ersatz: Durchschnitt der letzten 30 Tage
            record(monday.plusDays(3), Meal.Dinner, false, 400, unknown = 1),
            record(monday.plusDays(4), Meal.Breakfast, false, 100), // nie auswärts gefrühstückt
        )
        val recap = weekRecap(records, monday, 30)
        assertEquals((700 - 250) + (1200 - 400), recap.saved)
        assertEquals(1, recap.uncompared)
        assertEquals(1400, recap.away)
        assertEquals(750, recap.cooked)
        assertEquals(1, recap.incomplete)
        assertNull(recap.compare.first { it.meal == Meal.Breakfast }.away)
        assertNull(weekRecap(records, monday.minusWeeks(5), 30).saved)
        assertNull(weekRecap(records.filter { it.away }, monday, 30).saved)
    }

    @Test fun averagesOverWindowOrDash() {
        val records = listOf(
            record(monday, Meal.Lunch, true, 500, kcal = 700),
            record(monday.minusDays(1), Meal.Lunch, false, 300),
            record(monday.minusDays(30), Meal.Lunch, true, 9000, kcal = 9000),
        )
        assertEquals(MealAverage(700, 400), mealAverage(records, Meal.Lunch, monday, 30))
        assertEquals(MealAverage(null, null), mealAverage(records, Meal.Dinner, monday, 30))
    }

    @Test fun shortageOnlyForFrequentIngredients() {
        val used = listOf(Ingredient("Reis", 100.0, "g"), Ingredient("Tomate", 2.0))
        val cooked = (0L..2L).map { CookedMeal(monday.minusDays(it), "x", used) } + CookedMeal(monday, "y", listOf(Ingredient("Lauch", 1.0)))
        val pantry = listOf(Ingredient("Reis", 150.0, "g"), Ingredient("Tomate", 4.0))
        assertEquals(listOf("Reis"), shortages(pantry, cooked, monday)) // unter zwei Portionen, Tomate reicht für genau zwei
        assertEquals(listOf("Reis", "Tomate"), shortages(emptyList(), cooked, monday))
        assertEquals(emptyList<String>(), shortages(emptyList(), cooked.drop(1), monday)) // nur zweimal
        assertEquals(emptyList<String>(), shortages(emptyList(), cooked, monday.plusDays(20))) // zu alt
        val staple = listOf(Ingredient("Reis", 500.0, "g", staple = true, minimum = 600.0), Ingredient("Tomate", 9.0, stock = Stock.Plenty))
        assertEquals(listOf("Reis"), shortages(staple, cooked, monday))
        assertEquals("Wenig a, b, c und weitere: Einkauf empfohlen", shortageText(listOf("a", "b", "c", "d")))
        assertNull(shortageText(emptyList()))
    }

    @Test fun mealPriceMarksMissingAndUnitPrices() {
        val prices = mapOf(priceKey("Reis", "g") to 0.2)
        val cost = mealCost(listOf(Ingredient("Reis", 100.0, "g"), Ingredient("Tomate", 2.0)), prices)
        assertEquals(20, cost.cents)
        assertEquals(listOf("Tomate"), cost.unknown)
        assertEquals("Preis pro 100 g", priceLabel("g"))
        assertEquals("Preis pro Stück", priceLabel(""))
        assertEquals(20, mealCost(listOf(Ingredient("Reis", priceAmount("g"), "g")), prices).cents)
    }

    @Test fun radarWeekStartsOnMonday() {
        val refs = Nutrient.entries.associateWith { it.dailyDefault }
        val meals = listOf(CookedMeal(monday.minusDays(1), "So", listOf(Ingredient("Reis", 100.0, "g"))))
        assertEquals(0.0, calendarWeekShares(meals, monday, table, refs).getValue(Nutrient.Protein), 0.0)
        val before = calendarWeekShares(meals, monday.minusDays(7), table, refs).getValue(Nutrient.Protein)
        assertEquals(weekShares(meals, monday.minusDays(1), table, refs).getValue(Nutrient.Protein), before, 1e-9)
    }

    @Test fun caloriesAndRecapTimeAndCategory() {
        assertEquals(360, kcalOf(listOf(Ingredient("Reis", 100.0, "g")), table))
        assertNull(kcalOf(listOf(Ingredient("Sojasauce", 2.0, "EL")), table))
        val sunday = LocalDateTime.of(2026, 12, 20, 19, 0)
        assertEquals(sunday.withHour(20), nextRecap(sunday, LocalTime.of(20, 0)))
        assertEquals(sunday.plusDays(7).withHour(20), nextRecap(sunday.withHour(20), LocalTime.of(20, 0)))
        val item = Ingredient("Reis", 1.0, "kg", category = "Getreide")
        assertEquals(listOf(item), decodePantry(encodePantry(listOf(item))))
        assertEquals(listOf(Ingredient("Reis", 1.0, "kg")), decodePantry("Reis|1.0|kg"))
    }
}

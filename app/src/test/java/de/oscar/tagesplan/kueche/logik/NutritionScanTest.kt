/* Unit-Tests zu NutritionScan. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.kueche.logik.NutritionLabel.decodeFact
import de.oscar.tagesplan.kueche.logik.NutritionLabel.decodeFacts
import de.oscar.tagesplan.kueche.logik.NutritionLabel.encodeFact
import de.oscar.tagesplan.kueche.logik.NutritionLabel.encodeFacts
import de.oscar.tagesplan.kueche.logik.NutritionLabel.estimatedNames
import de.oscar.tagesplan.kueche.logik.NutritionLabel.factsKey
import de.oscar.tagesplan.kueche.logik.NutritionLabel.parseNutritionText
import de.oscar.tagesplan.kueche.logik.NutritionRules.NUTRITION_DAYS
import de.oscar.tagesplan.kueche.logik.NutritionRules.NUTRITION_MEAL_SHARE
import de.oscar.tagesplan.kueche.logik.NutritionRules.awayNutrients
import de.oscar.tagesplan.kueche.logik.NutritionRules.findFood
import de.oscar.tagesplan.kueche.logik.NutritionRules.kcalOf
import de.oscar.tagesplan.kueche.logik.NutritionRules.nutrientsOf
import de.oscar.tagesplan.kueche.logik.NutritionRules.parseNutritionTable
import de.oscar.tagesplan.kueche.logik.NutritionRules.weekShares
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu NutritionScan; die Testnamen beschreiben den jeweiligen Fall. */
class NutritionScanTest {
    private val table = parseNutritionTable(File("src/main/res/raw/naehrwerte.csv").readText())
    private val refs = Nutrient.entries.associateWith { it.dailyDefault }

    private val packaging = """
        Nährwerte pro 100 g
        Brennwert 1590 kJ / 376 kcal
        Fett 7,5 g
        davon gesättigte Fettsäuren 1,2 g
        Kohlenhydrate 62 g
        davon Zucker 12 g
        Ballaststoffe 9,0 g
        Eiweiß 11 g
        Salz 0,02 g
        Vitamin C 12 mg
        Vitamin B12 2,5 µg
        Eisen 3,5 mg
    """.trimIndent()

    @Test fun readsTheUsualGermanTable() {
        val r = parseNutritionText(packaging)
        assertEquals(376.0, r.kcal!!, 1e-9)
        assertEquals(7.5, r.fat!!, 1e-9) // nicht die gesättigten Fettsäuren
        assertEquals(62.0, r.carbs!!, 1e-9) // nicht der Zucker
        assertEquals(11.0, r.nutrients.getValue(Nutrient.Protein), 1e-9)
        assertEquals(9.0, r.nutrients.getValue(Nutrient.Fiber), 1e-9)
        assertEquals(12.0, r.nutrients.getValue(Nutrient.VitaminC), 1e-9)
        assertEquals(2.5, r.nutrients.getValue(Nutrient.VitaminB12), 1e-9)
        assertEquals(3.5, r.nutrients.getValue(Nutrient.Iron), 1e-9)
        assertNull(r.nutrients[Nutrient.Calcium]) // steht nicht drauf: bleibt geschätzt
    }

    @Test fun kilojouleAndUnitConversionAndGarbage() {
        assertEquals(100.0, parseNutritionText("Energie 418,4 kJ").kcal!!, 1e-6)
        assertEquals(0.12, parseNutritionText("Eisen 120 µg").nutrients.getValue(Nutrient.Iron), 1e-9)
        assertEquals(0.2, parseNutritionText("Calcium 0,0002 g").nutrients.getValue(Nutrient.Calcium) / 1000.0 * 1000.0, 1e-9)
        assertTrue(parseNutritionText("").isEmpty)
        assertTrue(parseNutritionText("Zutaten: Hafer, Zucker").isEmpty)
        assertNull(parseNutritionText("Brennwert 99999 kcal").kcal) // Lesefehler
    }

    @Test fun mensaSignWithPortionValues() {
        val r = parseNutritionText("Spaghetti Bolognese\nEnergie 2640 kJ (631 kcal)\nFett 21 g\nKohlenhydrate 80 g\nEiweiß 28 g")
        assertEquals(631.0, r.kcal!!, 1e-9)
        assertEquals(21.0, r.fat!!, 1e-9)
        assertEquals(28.0, r.nutrients.getValue(Nutrient.Protein), 1e-9)
    }

    @Test fun portionBecomesPer100AndStorageRoundTrips() {
        val portion = Facts(kcal = 150.0, fat = 3.0, nutrients = mapOf(Nutrient.Protein to 6.0))
        val per100 = portion.per100(30.0)
        assertEquals(500.0, per100.kcal!!, 1e-9)
        assertEquals(20.0, per100.nutrients.getValue(Nutrient.Protein), 1e-9)
        assertNull(per100.carbs)
        assertEquals(per100, decodeFact(encodeFact(per100)))
        val all = mapOf("müsli" to per100, "reis" to Facts(kcal = 1.0))
        assertEquals(all, decodeFacts(encodeFacts(all)))
        assertTrue(Facts().isEmpty)
    }

    @Test fun ownValuesBeatTheTableAndMissingOnesAreEstimated() {
        val rice = listOf(Ingredient("Reis", 100.0, "g"))
        assertEquals(360, kcalOf(rice, table))
        val own = mapOf(factsKey("Reis") to Facts(kcal = 100.0, nutrients = mapOf(Nutrient.Protein to 50.0)))
        assertEquals(100, kcalOf(rice, table, own))
        val n = nutrientsOf(rice, table, own)
        assertEquals(50.0, n.getValue(Nutrient.Protein), 1e-9)
        assertEquals(findFood(table, "Reis")!!.per100.getValue(Nutrient.Iron), n.getValue(Nutrient.Iron), 1e-9) // geschätzt
        // Eigene Zutat ohne Tabelleneintrag zählt mit ihren Angaben
        val muesli = listOf(Ingredient("Müsli", 50.0, "g"))
        assertNull(kcalOf(muesli, table))
        assertEquals(190, kcalOf(muesli, table, mapOf(factsKey("Müsli") to Facts(kcal = 380.0))))
        assertTrue(estimatedNames("Reis", table, Facts(kcal = 1.0, nutrients = mapOf(Nutrient.Protein to 1.0))).let { "Kalorien" !in it && "Eiweiß" !in it && "Eisen" in it })
        assertTrue(estimatedNames("Müsli", table, null).isEmpty())
    }

    @Test fun awayMealsFeedTheRadarWithReadValuesAndEstimates() {
        val day = LocalDate.of(2026, 12, 15)
        val read = MealRecord(day, Meal.Lunch, true, 450, kcal = 700, facts = Facts(kcal = 700.0, nutrients = mapOf(Nutrient.Protein to 30.0)))
        val n = awayNutrients(read)!!
        assertEquals(30.0, n.getValue(Nutrient.Protein), 1e-9) // gelesen
        assertNull(n[Nutrient.Iron]) // nichts erraten (seit 1.43.0)
        assertNull(awayNutrients(MealRecord(day, Meal.Lunch, true, 450, kcal = 700)))
        val shares = weekShares(emptyList(), day, table, refs, away = listOf(read))
        assertEquals(30.0 / (Nutrient.Protein.dailyDefault * NUTRITION_DAYS * NUTRITION_MEAL_SHARE), shares.getValue(Nutrient.Protein), 1e-9)
        // Selbst gekocht mit eigenen Werten (von Hand, seit 1.45.0) zählt über den Eintrag, ohne eigene Werte nicht.
        assertEquals(shares, weekShares(emptyList(), day, table, refs, away = listOf(read.copy(away = false))))
        assertEquals(0.0, weekShares(emptyList(), day, table, refs, away = listOf(read.copy(away = false, facts = null))).getValue(Nutrient.Protein), 0.0)
    }
}

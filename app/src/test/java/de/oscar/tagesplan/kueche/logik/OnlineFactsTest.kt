/* Unit-Tests zu OnlineFacts. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.kueche.logik.MealCosts.formatCents
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.NutritionRules.cookedKcal
import de.oscar.tagesplan.kueche.logik.OffResults.eatenGrams
import de.oscar.tagesplan.kueche.logik.OffResults.parseOffHits
import de.oscar.tagesplan.kueche.logik.OffResults.parseOnlineFacts
import de.oscar.tagesplan.kueche.logik.OffResults.scaleFacts
import de.oscar.tagesplan.kueche.logik.OffResults.withEstimate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit-Tests zu OnlineFacts; die Testnamen beschreiben den jeweiligen Fall. */
class OnlineFactsTest {
    private val json = """{"products":[
        {"nutriments":{"energy-kcal_100g":250,"proteins_100g":10,"fat_100g":8,"carbohydrates_100g":35,"vitamin-b12_100g":0.0000002}},
        {"nutriments":{"energy-kcal_100g":270,"proteins_100g":12,"fat_100g":10,"carbohydrates_100g":33}},
        {"nutriments":{}}]}"""

    @Test fun averagesHitsAndScalesToGrams() {
        val f = parseOnlineFacts(json, 200.0)!!
        assertEquals(520.0, f.kcal!!, 1e-6) // 260 je 100 g × 2
        assertEquals(22.0, f.nutrients.getValue(Nutrient.Protein), 1e-6)
        assertEquals(0.4, f.nutrients.getValue(Nutrient.VitaminB12), 1e-6) // 0,2 µg je 100 g × 2, nur ein Treffer nennt es
        assertNull(f.nutrients[Nutrient.Iron]) // nichts erfunden
    }

    @Test fun tooFewHitsOrGarbageGiveNothing() {
        assertNull(parseOnlineFacts("""{"products":[{"nutriments":{"energy-kcal_100g":250}}]}""", null))
        assertNull(parseOnlineFacts("kein json", null))
    }

    @Test fun cookedMealsGetOilSurcharge() {
        val table = listOf(Food("Reis", emptyList(), null, Nutrient.entries.associateWith { 0.0 }, 360.0))
        assertEquals(396, cookedKcal(listOf(Ingredient("Reis", 100.0, "g")), table)) // 360 × 1,10
    }

    @Test fun currencyIsShownEverywhere() {
        Currency.symbol = "$"
        assertEquals("3,50 $", formatEuro(350))
        assertEquals("3,50", formatCents(350))
        Currency.symbol = "€"
    }
}

/** Unit-Tests zu OffSearch; die Testnamen beschreiben den jeweiligen Fall. */
class OffSearchTest {
    private val json = """{"hits":[
        {"product_name":"Pizza","brands":["xx:Aldi"],"serving_quantity":350,"nutriments":{"energy-kcal_100g":200,"proteins_100g":10,"fat_100g":8}},
        {"product_name":"Riegel","serving_size":"40 g","nutriments":{"energy-kcal_serving":180,"carbohydrates_serving":20,"iron_serving":0.001}},
        {"product_name":"Ohne Kalorien","nutriments":{}},
        {"nutriments":{"energy-kcal_100g":100}}]}"""

    @Test fun readsServingAndPer100() {
        val (pizza, bar) = parseOffHits(json)!!
        assertEquals("Aldi", pizza.brand)
        assertEquals(350.0, pizza.servingGrams!!, 1e-9)
        assertEquals(40.0, bar.servingGrams!!, 1e-9)
        assertEquals(450.0, bar.per100.kcal!!, 1e-9) // 180 je 40 g
        assertEquals(50.0, bar.per100.carbs!!, 1e-9)
        assertEquals(2.5, bar.per100.nutrients.getValue(Nutrient.Iron), 1e-9) // mg
        assertNull(parseOffHits("<html>503</html>"))
        assertEquals(0, parseOffHits("""{"hits":[]}""")!!.size)
    }

    @Test fun scalesByPortionsOrGrams() {
        val pizza = parseOffHits(json)!!.first()
        assertEquals(175.0, eatenGrams("0,5", true, pizza.servingGrams)!!, 1e-9)
        assertEquals(120.0, eatenGrams("120", false, pizza.servingGrams)!!, 1e-9)
        assertNull(eatenGrams("1", true, null))
        assertNull(eatenGrams("0", false, null))
        val half = scaleFacts(pizza.per100, 175.0)
        assertEquals(350.0, half.kcal!!, 1e-9)
        assertEquals(17.5, half.nutrients.getValue(Nutrient.Protein), 1e-9)
        assertEquals(14.0, half.fat!!, 1e-9)
        assertNull(half.carbs)
    }
}

/** Unit-Tests zu EstimateMerge; die Testnamen beschreiben den jeweiligen Fall. */
class EstimateMergeTest {
    @Test fun estimateFillsGapsAndKeepsTypedValues() {
        val typed = MealRecord(java.time.LocalDate.of(2026, 12, 15), Meal.Lunch, true, 900, kcal = 700, facts = Facts(kcal = 700.0))
        val r = withEstimate(typed, Facts(500.0, 20.0, 60.0, mapOf(Nutrient.Protein to 25.0)))
        assertEquals(700, r.kcal)
        assertEquals(20.0, r.facts!!.fat!!, 1e-9)
        assertEquals(25.0, r.facts!!.nutrients.getValue(Nutrient.Protein), 1e-9)
        assertEquals(500, withEstimate(typed.copy(kcal = null, facts = null), Facts(500.0)).kcal)
    }
}

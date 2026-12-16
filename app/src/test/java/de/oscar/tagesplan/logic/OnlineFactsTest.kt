package de.oscar.tagesplan.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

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

/* Unit-Tests zu Nutrition. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.Dishes.shoppingList
import de.oscar.tagesplan.kueche.logik.NutritionRules.NUTRIENT_LOW_SHARE
import de.oscar.tagesplan.kueche.logik.NutritionRules.PIECE_GRAMS_DEFAULT
import de.oscar.tagesplan.kueche.logik.NutritionRules.SUGGEST_FOODS
import de.oscar.tagesplan.kueche.logik.NutritionRules.SUGGEST_NUTRIENTS
import de.oscar.tagesplan.kueche.logik.NutritionRules.decodeCooked
import de.oscar.tagesplan.kueche.logik.NutritionRules.decodeNutrientRefs
import de.oscar.tagesplan.kueche.logik.NutritionRules.encodeCooked
import de.oscar.tagesplan.kueche.logik.NutritionRules.encodeNutrientRefs
import de.oscar.tagesplan.kueche.logik.NutritionRules.findFood
import de.oscar.tagesplan.kueche.logik.NutritionRules.formatNutrient
import de.oscar.tagesplan.kueche.logik.NutritionRules.gramsOf
import de.oscar.tagesplan.kueche.logik.NutritionRules.lowNutrients
import de.oscar.tagesplan.kueche.logik.NutritionRules.mealShares
import de.oscar.tagesplan.kueche.logik.NutritionRules.nutrientsOf
import de.oscar.tagesplan.kueche.logik.NutritionRules.parseNutritionTable
import de.oscar.tagesplan.kueche.logik.NutritionRules.recentMeals
import de.oscar.tagesplan.kueche.logik.NutritionRules.suggestFoods
import de.oscar.tagesplan.kueche.logik.NutritionRules.weekShares
import java.io.File
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Nutrition; die Testnamen beschreiben den jeweiligen Fall. */
class NutritionTest {
    private val table = parseNutritionTable(File("src/main/res/raw/naehrwerte.csv").readText())
    private val today = LocalDate.of(2026, 12, 14)
    private val refs = Nutrient.entries.associateWith { it.dailyDefault }

    @Test fun tableCoversAllGroupsWithValidValues() {
        assertTrue(table.size >= 50)
        listOf("Paprika", "Orange", "Reis", "Linsen", "Hähnchen", "Lachs", "Milch", "Ei", "Mandeln").forEach { assertTrue(it, table.any { f -> f.name == it }) }
        table.forEach { f ->
            assertEquals(f.name, Nutrient.entries.size, f.per100.size)
            f.per100.values.forEach { assertTrue(f.name, it >= 0 && it < 2000) }
        }
        assertEquals(table.size, table.map { it.name.lowercase() }.toSet().size) // keine doppelten Namen
    }

    @Test fun lookupAndUnitConversion() {
        assertEquals("Ei", findFood(table, "Eier")?.name)
        assertEquals("Paprika", findFood(table, "rote Paprika")?.name)
        assertEquals("Tomate", findFood(table, "Tomaten")?.name)
        assertEquals("Grüne Bohnen", findFood(table, "grüne Bohnen")?.name)
        assertNull(findFood(table, "Sojasauce")) // ohne Eintrag: zählt nicht
        val egg = findFood(table, "Ei")!!
        assertEquals(165.0, gramsOf(Ingredient("Eier", 3.0), egg)!!, 1e-9) // 55 g je Stück
        assertEquals(30.0, gramsOf(Ingredient("Ei", 2.0, "EL"), egg)!!, 1e-9)
        assertEquals(500.0, gramsOf(Ingredient("Ei", 0.5, "kg"), egg)!!, 1e-9)
        assertNull(gramsOf(Ingredient("Ei"), egg)) // ohne Menge: zählt nicht
        assertEquals(PIECE_GRAMS_DEFAULT, gramsOf(Ingredient("Reis", 1.0, "Stk"), findFood(table, "Reis")!!)!!, 1e-9)
    }

    @Test fun recipeNutrientsAndMealShares() {
        val dish = listOf(Ingredient("Paprika", 1.0), Ingredient("Reis", 100.0, "g"), Ingredient("Sojasauce", 2.0, "EL"))
        val n = nutrientsOf(dish, table)
        val paprika = findFood(table, "Paprika")!!
        assertEquals(paprika.per100.getValue(Nutrient.VitaminC) * 1.6, n.getValue(Nutrient.VitaminC), 1e-6)
        val shares = mealShares(n, refs)
        assertTrue(shares.getValue(Nutrient.VitaminC) > 1.0) // eine Paprika deckt eine Mahlzeit locker
    }

    @Test fun weekCountsOnlyLastSevenDaysAndFindsLowOnes() {
        val meal = CookedMeal(today, "Reis", listOf(Ingredient("Reis", 150.0, "g")))
        val old = CookedMeal(today.minusDays(7), "Alt", listOf(Ingredient("Paprika", 20.0)))
        assertEquals(listOf(meal), recentMeals(listOf(meal, old), today))
        val shares = weekShares(listOf(meal, old), today, table, refs)
        assertEquals(0.0, shares.getValue(Nutrient.VitaminC), 1e-9) // alte Paprika zählt nicht mehr
        val low = lowNutrients(shares)
        assertEquals(SUGGEST_NUTRIENTS, low.size)
        assertTrue(low.all { shares.getValue(it) < NUTRIENT_LOW_SHARE })
        // Richtwert halbiert → doppelter Anteil
        val half = weekShares(listOf(meal), today, table, refs + (Nutrient.Protein to Nutrient.Protein.dailyDefault / 2))
        assertEquals(shares.getValue(Nutrient.Protein) * 2, half.getValue(Nutrient.Protein), 1e-9)
    }

    @Test fun suggestionsPreferPantryAndRecipes() {
        val plain = suggestFoods(Nutrient.VitaminC, table, emptyList())
        assertEquals(SUGGEST_FOODS, plain.size)
        assertEquals("Paprika", plain.first().name) // meistes Vitamin C je 100 g
        val withOrange = suggestFoods(Nutrient.VitaminC, table, listOf("Orangen"))
        assertEquals("Orange", withOrange.first().name) // im Vorrat: zuerst
        assertTrue(suggestFoods(Nutrient.VitaminB12, table, emptyList()).all { it.per100.getValue(Nutrient.VitaminB12) > 0 })
    }

    @Test fun storageRoundTrips() {
        val meals = listOf(CookedMeal(today, "Pfanne", listOf(Ingredient("Reis", 150.0, "g"), Ingredient("Salz"))))
        assertEquals(meals, decodeCooked(encodeCooked(meals)))
        val refs2 = mapOf(Nutrient.VitaminC to 110.0)
        assertEquals(refs2, decodeNutrientRefs(encodeNutrientRefs(refs2)))
        assertEquals(emptyMap<Nutrient, Double>(), decodeNutrientRefs(setOf("Unbekannt=3", "Iron=-1", "kaputt")))
        assertEquals("12 mg", formatNutrient(Nutrient.Iron, 12.4))
        assertEquals("0,5 µg", formatNutrient(Nutrient.VitaminB12, 0.5))
    }

    @Test fun extraShoppingStaysUntilChecked() {
        val list = shoppingList(emptyList(), emptyList(), 0, extra = listOf(Ingredient("Paprika")))
        assertEquals(listOf(Ingredient("Paprika")), list)
    }
}

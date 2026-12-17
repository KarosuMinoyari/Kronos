/* Unit-Tests zu Pantry. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.kueche.logik.Dishes.kitchenHint
import de.oscar.tagesplan.kueche.logik.Dishes.missingFor
import de.oscar.tagesplan.kueche.logik.Dishes.restockHint
import de.oscar.tagesplan.kueche.logik.Dishes.shoppingList
import de.oscar.tagesplan.kueche.logik.KitchenCodec.decodePantry
import de.oscar.tagesplan.kueche.logik.KitchenCodec.encodePantry
import de.oscar.tagesplan.kueche.logik.Pantry.addToPantry
import de.oscar.tagesplan.kueche.logik.Pantry.adjustAmount
import de.oscar.tagesplan.kueche.logik.Pantry.cook
import de.oscar.tagesplan.kueche.logik.Pantry.isLow
import de.oscar.tagesplan.kueche.logik.Pantry.newlyLow
import de.oscar.tagesplan.kueche.logik.Pantry.restockList
import de.oscar.tagesplan.kueche.logik.Pantry.setStock
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Pantry; die Testnamen beschreiben den jeweiligen Fall. */
class PantryTest {
    private val rice = Ingredient("Reis", 500.0, "g", staple = true, minimum = 300.0)
    private val dish = Dish("d1", "Reispfanne", listOf(Ingredient("Reis", 250.0, "g"), Ingredient("Salz")), 20)

    @Test fun cookingSubtractsAndNeverGoesNegative() {
        var pantry = listOf(rice, Ingredient("Salz"))
        pantry = cook(pantry, dish.ingredients)
        assertEquals(250.0, pantry[0].amount!!, 1e-9)
        assertEquals(Ingredient("Salz"), pantry[1]) // ohne Zahl: unverändert
        pantry = cook(pantry, listOf(Ingredient("reis", 900.0, "g")))
        assertEquals(0.0, pantry[0].amount!!, 1e-9) // nie negativ
        // kg wird in g umgerechnet, unvereinbare Einheit nicht abgezogen
        assertEquals(0.0, cook(listOf(rice), listOf(Ingredient("Reis", 1.0, "kg")))[0].amount!!, 1e-9)
        assertEquals(500.0, cook(listOf(rice), listOf(Ingredient("Reis", 1.0, "Dose")))[0].amount!!, 1e-9)
    }

    @Test fun stapleBelowMinimumGoesOnShoppingListOnce() {
        val before = listOf(rice)
        val after = cook(before, dish.ingredients) // 250 < 300
        assertTrue(isLow(after[0]))
        assertEquals(after, newlyLow(before, after))
        assertEquals(emptyList<Ingredient>(), newlyLow(after, cook(after, listOf(Ingredient("Reis", 10.0, "g"))))) // schon knapp: keine zweite Meldung
        assertEquals(listOf(Ingredient("Reis", 50.0, "g")), restockList(after))
        assertEquals(listOf(Ingredient("Reis", 50.0, "g")), shoppingList(emptyList(), after, 0))
        assertEquals("Einkaufen: Reis", restockHint(restockList(after)))
        assertNull(restockHint(restockList(before)))
        // Abhaken: in den Vorrat, Standardsache und Mindestmenge bleiben, nicht mehr knapp.
        val bought = addToPantry(after, restockList(after))
        assertEquals(rice.copy(amount = 300.0), bought[0])
        assertFalse(isLow(bought[0]))
        assertFalse(isLow(Ingredient("Reis", 0.0, "g"))) // keine Standardsache: nie knapp
    }

    @Test fun manualStockOverridesNumber() {
        val pantry = listOf(rice)
        val empty = setStock(pantry, "reis", Stock.Empty)
        assertEquals(0.0, empty[0].amount!!, 1e-9)
        assertTrue(isLow(empty[0]))
        assertEquals(listOf(Ingredient("Reis", 300.0, "g")), restockList(empty)) // leer: ganze Mindestmenge
        assertEquals(listOf(Ingredient("Reis", 250.0, "g")), missingFor(dish, empty).take(1))
        val low = setStock(pantry, "Reis", Stock.Low)
        assertTrue(isLow(low[0]))
        assertEquals(500.0, low[0].amount!!, 1e-9)
        val plenty = setStock(listOf(rice.copy(amount = 10.0)), "Reis", Stock.Plenty)
        assertFalse(isLow(plenty[0]))
        assertTrue(missingFor(dish, plenty + Ingredient("Salz")).isEmpty()) // viel = genug
        // Einkauf nach „leer“: zählt ab 0, Stand gilt nicht mehr
        val refilled = addToPantry(empty, listOf(Ingredient("Reis", 1000.0, "g")))
        assertEquals(1000.0, refilled[0].amount!!, 1e-9)
        assertNull(refilled[0].stock)
        // ohne Zahl: Standardsache wird über den Stand knapp
        val milk = Ingredient("Milch", staple = true)
        assertFalse(isLow(milk))
        assertTrue(isLow(setStock(listOf(milk), "Milch", Stock.Empty)[0]))
        assertEquals(listOf(Ingredient("Milch")), restockList(setStock(listOf(milk), "Milch", Stock.Empty)))
    }

    @Test fun quickAdjustSteps() {
        assertEquals(275.0, adjustAmount(250.0, "g", 1), 1e-9)
        assertEquals(0.0, adjustAmount(10.0, "g", -1), 1e-9)
        assertEquals(4.0, adjustAmount(3.0, "", 1), 1e-9)
        assertEquals(0.4, adjustAmount(0.5, "l", -1), 1e-9)
    }

    @Test fun codecKeepsNewFieldsAndReadsOldLines() {
        val pantry = listOf(rice.copy(stock = Stock.Low), Ingredient("Milch"), Ingredient("Salz", staple = true))
        assertEquals(pantry, decodePantry(encodePantry(pantry)))
        assertEquals(listOf(Ingredient("Nudeln", 250.0, "g"), Ingredient("Milch")), decodePantry("Nudeln|250.0|g\nMilch||"))
    }

    @Test fun hintCombinesDinnerAndShopping() {
        assertEquals("Heute: Reispfanne · 20 Min Kochzeit\nEinkaufen: Reis", kitchenHint(dish, listOf(Ingredient("Reis"))))
        assertNull(kitchenHint(null, emptyList()))
    }
}

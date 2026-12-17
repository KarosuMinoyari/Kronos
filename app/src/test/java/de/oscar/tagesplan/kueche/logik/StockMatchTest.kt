/* Unit-Tests zu StockMatch. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.Ingredients.notDeductible
import de.oscar.tagesplan.kueche.logik.Ingredients.parseIngredient
import de.oscar.tagesplan.kueche.logik.MealLog.recook
import de.oscar.tagesplan.kueche.logik.Pantry.addToPantry
import de.oscar.tagesplan.kueche.logik.Pantry.cook
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu StockMatch; die Testnamen beschreiben den jeweiligen Fall. */
class StockMatchTest {
    @Test
    fun toastIsDeductedAcrossNamesAndUnits() {
        val used = listOf(Ingredient("Toast", 4.0, "Scheiben"))
        listOf(Ingredient("Toast", 20.0, "Stk"), Ingredient("Toastbrot", 20.0), Ingredient("Scheiben Toast", 20.0)).forEach {
            assertEquals(16.0, cook(listOf(it), used)[0].amount!!, 1e-9)
        }
        assertEquals(Ingredient("Toast", 2.0, "Scheiben"), parseIngredient("2 Scheiben Toast"))
    }

    @Test
    fun editingBooksOnlyTheDifference() {
        val pantry = listOf(Ingredient("Toast", 16.0, "Scheiben"))
        val redo = recook(pantry, listOf(Ingredient("Toast", 4.0, "Scheiben")), listOf(Ingredient("Toast", 2.0, "Scheiben")))
        assertEquals(18.0, redo.pantry[0].amount!!, 1e-9)
        assertEquals(20.0, recook(redo.pantry, redo.used, null).pantry[0].amount!!, 1e-9)
    }

    @Test
    fun weightsConvertAndPacksAreReported() {
        assertEquals(800.0, cook(listOf(Ingredient("Reis", 1000.0, "g")), listOf(Ingredient("Reis", 0.2, "kg")))[0].amount!!, 1e-9)
        assertEquals(1500.0, addToPantry(listOf(Ingredient("Reis", 1000.0, "g")), listOf(Ingredient("reis", 0.5, "kg")))[0].amount!!, 1e-9)
        val pack = listOf(Ingredient("Toast", 1.0, "Pck"))
        assertEquals(pack, cook(pack, listOf(Ingredient("Toast", 2.0, "Scheiben"))))
        assertTrue(notDeductible(pack, listOf(Ingredient("Toast", 2.0, "Scheiben"))).single().contains("Pck"))
    }
}

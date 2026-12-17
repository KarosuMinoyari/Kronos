/* Unit-Tests zu IngredientFields. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.Ingredients.ingredientFrom
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit-Tests zu IngredientFields; die Testnamen beschreiben den jeweiligen Fall. */
class IngredientFieldsTest {
    @Test fun nameAndAmountFields() {
        assertEquals(Ingredient("Nudeln", 250.0, "g"), ingredientFrom(" Nudeln ", "250 g"))
        assertEquals(Ingredient("Nudeln", 250.0, "g"), ingredientFrom("Nudeln", "250G"))
        assertEquals(Ingredient("Milch", 0.5, "l"), ingredientFrom("Milch", "0,5 l"))
        assertEquals(Ingredient("Eier", 3.0), ingredientFrom("Eier", "3"))
        assertEquals(Ingredient("Öl", 1.0, "EL"), ingredientFrom("Öl", "1 el."))
        assertEquals(Ingredient("Salz"), ingredientFrom("Salz", ""))
        assertNull(ingredientFrom("Brot", "2 Stapel"))
        assertNull(ingredientFrom("Reis", "viel"))
        assertNull(ingredientFrom("Reis", "0"))
    }
}

/* Unit-Tests zu MealInput. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu MealInput; die Testnamen beschreiben den jeweiligen Fall. */
class MealInputTest {
    private val input = MealInput(
        InputKind.Meal, Meal.Lunch, away = true,
        typed = mapOf("Price" to "12,50", "Kcal" to "840"), target = "Protein", read = setOf("Kcal"),
        extras = mapOf(Nutrient.Iron to 2.5), dishId = "d1", amounts = listOf(Ingredient("Nudeln", 250.0, "g")),
    )

    @Test fun roundTripKeepsEveryField() {
        assertEquals(input, MealInput.decode(input.encode()))
        val snack = MealInput(InputKind.Snack, snackId = 42, typed = mapOf("Kcal" to "200"))
        assertEquals(snack, MealInput.decode(snack.encode()))
    }

    @Test fun survivesUnlockAndGalleryByRestoringFromTheSavedText() {
        // Die Activity wird nach Entsperren/Galerie neu aufgebaut: aus dem gespeicherten Text kommt derselbe Stand zurück,
        // samt Kalorien, Preis und Auswahl; ein danach gelesenes Foto kommt als Vorschlag dazu.
        val saved = input.encode()
        val restored = MealInput.decode(saved)
        assertTrue(restored.active)
        assertEquals("12,50", restored.typed["Price"])
        val withPhoto = restored.copy(typed = restored.typed + ("Protein" to "31"), read = restored.read + "Protein")
        assertEquals("840", withPhoto.typed["Kcal"])
        assertEquals("31", withPhoto.typed["Protein"])
    }

    @Test fun brokenOrMissingTextMeansNoInputNeverACrash() {
        assertFalse(MealInput.decode(null).active)
        assertFalse(MealInput.decode("").active)
        assertFalse(MealInput.decode("{kaputt").active)
        assertEquals(MealInput(), MealInput.decode("{\"kind\":\"Meal\"}"))
    }
}

/* Unit-Tests zu Kitchen. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.logik.CookBlocks.isCookBlock
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.kueche.logik.Dishes.dinnerHint
import de.oscar.tagesplan.kueche.logik.Dishes.dinnerOn
import de.oscar.tagesplan.kueche.logik.Dishes.isReady
import de.oscar.tagesplan.kueche.logik.Dishes.missingFor
import de.oscar.tagesplan.kueche.logik.Dishes.shoppingList
import de.oscar.tagesplan.kueche.logik.Ingredients.formatIngredient
import de.oscar.tagesplan.kueche.logik.Ingredients.parseIngredient
import de.oscar.tagesplan.kueche.logik.KitchenCodec.decodeDishes
import de.oscar.tagesplan.kueche.logik.KitchenCodec.decodePantry
import de.oscar.tagesplan.kueche.logik.KitchenCodec.encodeDishes
import de.oscar.tagesplan.kueche.logik.KitchenCodec.encodePantry
import de.oscar.tagesplan.kueche.logik.Pantry.addToPantry
import de.oscar.tagesplan.kueche.logik.Pantry.usedUp
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Beispiel-Rezepte nur für die Tests (seit 1.32.0 baut die App keine Rezepte mehr ein). */
private val SampleDishes = listOf(
    Dish("pasta", "Pasta mit Tomatensauce", listOf(Ingredient("Nudeln", 250.0, "g"), Ingredient("Tomaten", 1.0, "Dose"), Ingredient("Zwiebel", 1.0), Ingredient("Olivenöl")), 20),
    Dish("reis", "Reis mit Gemüse", listOf(Ingredient("Reis", 150.0, "g"), Ingredient("Gemüse", 300.0, "g"), Ingredient("Sojasauce")), 25),
    Dish("omelett", "Omelett", listOf(Ingredient("Eier", 3.0), Ingredient("Milch"), Ingredient("Käse")), 10),
)

/** Unit-Tests zu Kitchen; die Testnamen beschreiben den jeweiligen Fall. */
class KitchenTest {
    private val omelett = SampleDishes.first { it.id == "omelett" }
    private val pasta = SampleDishes.first { it.id == "pasta" }

    @Test fun parse() {
        assertEquals(Ingredient("Nudeln", 250.0, "g"), parseIngredient("250 g Nudeln"))
        assertEquals(Ingredient("Eier", 3.0), parseIngredient(" 3  Eier "))
        assertEquals(Ingredient("Milch", 0.5, "l"), parseIngredient("0,5 l Milch"))
        assertEquals(Ingredient("Milch"), parseIngredient("Milch"))
        assertNull(parseIngredient("  "))
        assertEquals("250 g Nudeln", formatIngredient(parseIngredient("250 g Nudeln")!!))
    }

    @Test fun cookReady() {
        val pantry = listOf(Ingredient("eier", 6.0), Ingredient("Milch"), Ingredient("Käse", 200.0, "g"))
        assertTrue(isReady(omelett, pantry))
        assertFalse(isReady(omelett, pantry.drop(1)))
    }

    @Test fun missingAmounts() {
        val pantry = listOf(Ingredient("Eier", 2.0), Ingredient("Milch"))
        assertEquals(listOf(Ingredient("Eier", 1.0), Ingredient("Käse")), missingFor(omelett, pantry))
        // andere Einheit: nicht umgerechnet, gilt als vorhanden
        assertEquals(emptyList<Ingredient>(), missingFor(pasta, listOf(Ingredient("Nudeln", 1.0, "kg"), Ingredient("Tomaten", 1.0, "Dose"), Ingredient("Zwiebel", 2.0), Ingredient("Olivenöl"))))
    }

    @Test fun shoppingFillsUpToThreshold() {
        val pantry = listOf(Ingredient("Eier", 3.0), Ingredient("Milch"), Ingredient("Käse"))
        // Omelett kochbereit, Schwelle 2 → das Gericht mit den wenigsten fehlenden Zutaten kommt dazu (Reis: 3, Pasta: 4)
        val list = shoppingList(SampleDishes, pantry, 2)
        assertEquals(listOf("Reis", "Gemüse", "Sojasauce"), list.map { it.name })
        assertEquals(emptyList<Ingredient>(), shoppingList(SampleDishes, pantry, 1))
        // Gericht für heute Abend kommt immer drauf
        assertEquals(4, shoppingList(SampleDishes, pantry, 1, dinner = pasta).size)
    }

    @Test fun checkedItemsMoveToPantry() {
        val pantry = listOf(Ingredient("Eier", 1.0))
        val list = shoppingList(listOf(omelett), pantry, 1)
        val after = addToPantry(pantry, list)
        assertTrue(isReady(omelett, after))
        assertEquals(Ingredient("Eier", 3.0), after.first())
        assertEquals(emptyList<Ingredient>(), shoppingList(listOf(omelett), after, 1))
        assertFalse(isReady(omelett, usedUp(after, "EIER")))
    }

    @Test fun dinnerOnlyForItsDay() {
        val day = LocalDate.of(2026, 12, 13)
        val choice = DinnerChoice("pasta", day)
        assertEquals(pasta, dinnerOn(choice, SampleDishes, day))
        assertNull(dinnerOn(choice, SampleDishes, day.plusDays(1)))
        assertNull(dinnerOn(DinnerChoice("weg", day), SampleDishes, day))
        assertEquals("Heute: Pasta mit Tomatensauce · 20 Min Kochzeit", dinnerHint(pasta))
    }

    @Test fun cookBlockInDefaultPlan() {
        assertEquals(listOf("Kochen und Abendessen"), DefaultPlan.filter(::isCookBlock).map { it.title })
    }

    @Test fun codecRoundTrip() {
        assertEquals(SampleDishes, decodeDishes(encodeDishes(SampleDishes)))
        val pantry = listOf(Ingredient("Nudeln", 250.0, "g"), Ingredient("Milch"))
        assertEquals(pantry, decodePantry(encodePantry(pantry)))
        assertNull(decodeDishes("kaputt"))
    }
}

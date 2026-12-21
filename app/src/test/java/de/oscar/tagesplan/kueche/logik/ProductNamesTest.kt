/* Unit-Tests zu ProductNames. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.ProductNames.applyNames
import de.oscar.tagesplan.kueche.logik.ProductNames.cleanProductName
import de.oscar.tagesplan.kueche.logik.ProductNames.decodeNames
import de.oscar.tagesplan.kueche.logik.ProductNames.encodeNames
import de.oscar.tagesplan.kueche.logik.ProductNames.friendlyName
import de.oscar.tagesplan.kueche.logik.ProductNames.nameKey
import de.oscar.tagesplan.kueche.logik.ReceiptOcr.parseReceiptOcr
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit-Tests zu ProductNames; die Testnamen beschreiben den jeweiligen Fall. */
class ProductNamesTest {
    @Test fun stripsBrandsAndPackSizeWords() {
        val l = parseReceiptOcr("DENNER POULET FAMILYPACK 8,90")
        assertEquals("Poulet", l.single().item.name)
    }

    @Test fun builtInListAndLearnedNamesApply() {
        val raw = parseReceiptOcr("DENNER POULET FAMILYPACK 8,90")
        assertEquals("Hühnerbrust", applyNames(raw, emptyMap()).single().item.name)
        assertEquals("Hähnchenkeule", applyNames(raw, mapOf(nameKey("Poulet") to "Hähnchenkeule")).single().item.name)
    }

    @Test fun unknownNamesStayAndCleaningNeverEmptiesAName() {
        assertEquals("Nudeln", friendlyName("Nudeln", emptyMap()))
        assertEquals("Bio", cleanProductName("Bio"))
    }

    @Test fun learnedNamesSurviveStorage() {
        val m = mapOf("poulet" to "Hühnerbrust", "milch" to "Vollmilch")
        assertEquals(m, decodeNames(encodeNames(m)))
    }

    @Test fun similarSpellingsAndCompoundsMapToTheIngredient() {
        assertEquals("Hühnerbrust", friendlyName("Pouletbrüstli", emptyMap()))
        assertEquals("Hühnerbrust", friendlyName("Poulat", emptyMap()))
        assertEquals("Hühnerschenkel", friendlyName("Poulet Schenkel Bio", emptyMap()))
        assertEquals("Karotten", friendlyName("Rueebli", emptyMap()))
        assertEquals("Nudeln", friendlyName("Nudeln", emptyMap()))
    }

    @Test fun learnedNameBeatsBuiltInForSimilarWords() {
        assertEquals("Pouletgeschnetzeltes", friendlyName("Poulet Familypack", mapOf("poulet" to "Pouletgeschnetzeltes")))
    }
}

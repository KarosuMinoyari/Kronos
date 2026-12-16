package de.oscar.tagesplan.logic

import org.junit.Assert.assertEquals
import org.junit.Test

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
}

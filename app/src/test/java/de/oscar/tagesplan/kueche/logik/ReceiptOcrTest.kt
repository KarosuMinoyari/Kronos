/* Unit-Tests zu ReceiptOcr. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.ReceiptOcr.parseReceiptOcr
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu ReceiptOcr; die Testnamen beschreiben den jeweiligen Fall. */
class ReceiptOcrTest {
    private val bon = """
        COOP
        Filiale Zürich Tel 044 123 45 67
        Datum 12.12.2026 18:32
        NUDELN 500G 1,29 B
        MILCH 1L 1,55
        2 x BANANEN 2,40
        4711 HAFERFLOCKEN 1,89 A
        Pfand 0,25
        Rabatt -0,50
        TOMATEN 0,99 *
        Summe 8,12
        EC-Karte 8,12
        MwSt 7,7 % 0,58
        Vielen Dank
    """.trimIndent()

    @Test fun readsItemsWithWeightVolumeAndPrice() {
        val lines = parseReceiptOcr(bon)
        assertEquals(
            listOf(
                ReceiptLine(Ingredient("Nudeln", 500.0, "g"), 129),
                ReceiptLine(Ingredient("Milch", 1.0, "l"), 155),
                ReceiptLine(Ingredient("Bananen", 2.0, ""), 240),
                ReceiptLine(Ingredient("Haferflocken"), 189),
                ReceiptLine(Ingredient("Tomaten"), 99),
            ),
            lines,
        )
    }

    @Test fun skipsTotalsPaymentDepositDiscountAndHeader() {
        val names = parseReceiptOcr(bon).map { it.item.name.lowercase() }
        listOf("summe", "ec", "mwst", "pfand", "rabatt", "coop", "datum", "filiale").forEach { bad -> assertTrue(bad, names.none { bad in it }) }
    }

    @Test fun garbageAndEmptyTextGiveNoItems() {
        assertEquals(emptyList<ReceiptLine>(), parseReceiptOcr(""))
        assertEquals(emptyList<ReceiptLine>(), parseReceiptOcr("§§ 12 ?? \n 3,50\n   \n--- 1,00"))
    }

    @Test fun decimalCommaAndDotBothWorkAndKgIsKept() {
        val l = parseReceiptOcr("REIS 1,5KG 2.99 EUR")
        assertEquals(ReceiptLine(Ingredient("Reis", 1.5, "kg"), 299), l.single())
    }

    @Test fun nameAndPriceOnSeparateLinesAreJoined() {
        val l = parseReceiptOcr("DENNER POULET FAMILYPACK\n2 x 4,45 B\nSumme 8,90")
        assertEquals(ReceiptLine(Ingredient("Poulet", 2.0, ""), 445), l.single())
    }

    @Test fun commonPriceReadingErrorsAreRepaired() {
        val l = parseReceiptOcr("BUTTER 2,O5")
        assertEquals(205, l.single().cents)
    }
}

/*
 * Macht aus erkanntem Bon-Text Einkaufsposten.
 *
 * Kassenbon vom Foto (seit 1.42.0): die lokale Texterkennung liefert den Bon als Text, dieser Parser macht daraus Posten.
 * Bon-Abkürzungen („BIO VOLLM.“, „TOM.PASSIERT“) erkennt er nicht immer; deshalb werden die Posten immer als Karteikarten
 * zum Bestätigen vorgeschlagen.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.ProductNames.cleanProductName
import java.util.Locale

/** Macht aus erkanntem Bon-Text Einkaufsposten. */
object ReceiptOcr {
    /** Preis am Zeilenende, mit optionaler Währung */
    private val OcrPrice = Regex("(-?\\d{1,4}[.,]\\d{2})\\s*(?:€|EUR|CHF|Fr\\.?)?\\s*[A-Za-z*]?\\s*$")

    /** Zeilen, die keine Ware sind (Summe, Zahlung, Pfand …) */
    private val OcrSkip = Regex(
        "summe|total|gesamt|zu zahlen|zahlung|\\bec\\b|\\bbar\\b|karte|mwst|\\bust\\b|steuer|rückgeld|rueckgeld|wechselgeld|datum|\\btel\\b|filiale|danke|\\bbeleg|kasse|pfand|rabatt|gutschein|coupon|punkte|payback|\\bbon\\b|ihr einkauf",
        RegexOption.IGNORE_CASE,
    )

    /** Gewicht oder Volumen im Namen */
    private val OcrWeight = Regex("(\\d+(?:[.,]\\d+)?)\\s*(kg|g|ml|l)\\b", RegexOption.IGNORE_CASE)

    /** Stückzahl am Zeilenanfang („2 x“) */
    private val OcrCount = Regex("^(\\d{1,2})\\s*[x×]\\s+")

    /** Artikelnummer am Zeilenanfang */
    private val OcrArticle = Regex("^\\d{4,}\\s+")

    /**
     * Posten aus dem erkannten Bontext; Zeilen ohne Preis, Summen- und Zahlzeilen und Zeilen ohne Namen fallen weg.
     *
     * @param text Text
     * @return Posten
     */
    fun parseReceiptOcr(text: String): List<ReceiptLine> = text.lines().map(String::trim).mapNotNull { line ->
        if (line.isEmpty() || OcrSkip.containsMatchIn(line)) return@mapNotNull null
        val price = OcrPrice.find(line) ?: return@mapNotNull null
        val cents = parseCents(price.groupValues[1].removePrefix("-")) ?: return@mapNotNull null
        if (price.groupValues[1].startsWith("-")) return@mapNotNull null // Abzüge sind keine Zutaten
        var name = line.substring(0, price.range.first).replace(OcrArticle, "").trim()
        var amount: Double? = null
        var unit = ""
        OcrWeight.find(name)?.let { w ->
            amount = w.groupValues[1].replace(',', '.').toDoubleOrNull()
            unit = w.groupValues[2].lowercase()
            name = name.removeRange(w.range)
        } ?: OcrCount.find(name)?.let { c ->
            amount = c.groupValues[1].toDouble()
            name = name.removeRange(c.range)
        }
        name = name.replace(Regex("[^\\p{L} \\-]"), " ").replace(Regex("\\s+"), " ").trim()
        if (name.count { it.isLetter() } < 2) return@mapNotNull null
        val pretty = cleanProductName(name).lowercase(Locale.GERMAN).replaceFirstChar { it.titlecase(Locale.GERMAN) }
        ReceiptLine(Ingredient(pretty, amount?.takeIf { it > 0 }, if (amount != null) unit else ""), cents)
    }
}

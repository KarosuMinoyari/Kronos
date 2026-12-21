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
    private val OcrPrice = Regex("(-?(?=[\\dOIl]*\\d)[\\dOIl]{1,4}[.,]\\s?[\\dOIl]{2})\\s*(?:€|EUR|CHF|Fr\\.?)?\\s*[A-Za-z*]?\\s*$")

    /** Zeile, die nur Menge und Preis trägt („2 x 1,20“, „3,60 B“); gehört zum Namen der Zeile davor */
    private val OcrPriceOnly = Regex("^(?:\\d{1,2}\\s*[x×*]\\s*)?(?:-?[\\dOIl]{1,4}[.,]\\s?[\\dOIl]{2}\\s*){1,2}(?:€|EUR|CHF)?\\s*[A-Za-z*]?$")

    /**
     * Preis wie gelesen in Rappen; häufige Lesefehler (O statt 0, I und l statt 1) und ein Leerzeichen nach dem Komma werden geglättet.
     *
     * @param raw Preis als Text
     * @return Rappen (Cent) oder null
     */
    private fun priceCents(raw: String): Int? =
        parseCents(raw.removePrefix("-").replace('O', '0').replace('I', '1').replace('l', '1').replace(" ", ""))

    /**
     * Name-Zeile ohne Preis mit der Preiszeile darunter verbinden (Tesseract trennt breite Bons gern in zwei Zeilen).
     *
     * @param lines Zeilen des Bons
     * @return Zeilen, bei denen Name und Preis zusammenstehen
     */
    private fun joinSplitLines(lines: List<String>): List<String> {
        val out = ArrayList<String>()
        var i = 0
        while (i < lines.size) {
            val cur = lines[i]
            val next = lines.getOrNull(i + 1)
            val nameOnly = cur.count { it.isLetter() } >= 3 && !OcrPrice.containsMatchIn(cur) && !OcrSkip.containsMatchIn(cur)
            if (nameOnly && next != null && OcrPriceOnly.matches(next)) { out += "$cur $next"; i += 2 } else { out += cur; i++ }
        }
        return out
    }

    /** Zeilen, die keine Ware sind (Summe, Zahlung, Pfand …) */
    private val OcrSkip = Regex(
        "summe|total|gesamt|zu zahlen|zahlung|\\bec\\b|\\bbar\\b|karte|mwst|\\bust\\b|steuer|rückgeld|rueckgeld|wechselgeld|datum|\\btel\\b|filiale|danke|\\bbeleg|kasse|pfand|rabatt|gutschein|coupon|punkte|payback|\\bbon\\b|ihr einkauf",
        RegexOption.IGNORE_CASE,
    )

    /** Gewicht oder Volumen im Namen */
    private val OcrWeight = Regex("(\\d+(?:[.,]\\d+)?)\\s*(kg|g|ml|l)\\b", RegexOption.IGNORE_CASE)

    /** Stückzahl am Zeilenanfang („2 x“) */
    private val OcrCount = Regex("^(\\d{1,2})\\s*[x×]\\s+")

    /** Stückzahl am Namensende („… 2 x“), entsteht beim Verbinden mit der Preiszeile */
    private val OcrTrailingCount = Regex("\\s(\\d{1,2})\\s*[x×*]$")

    /** Artikelnummer am Zeilenanfang */
    private val OcrArticle = Regex("^\\d{4,}\\s+")

    /**
     * Posten aus dem erkannten Bontext; Zeilen ohne Preis, Summen- und Zahlzeilen und Zeilen ohne Namen fallen weg.
     *
     * @param text Text
     * @return Posten
     */
    fun parseReceiptOcr(text: String): List<ReceiptLine> = joinSplitLines(text.lines().map(String::trim)).mapNotNull { line ->
        if (line.isEmpty() || OcrSkip.containsMatchIn(line)) return@mapNotNull null
        val price = OcrPrice.find(line) ?: return@mapNotNull null
        val cents = priceCents(price.groupValues[1]) ?: return@mapNotNull null
        if (price.groupValues[1].startsWith("-")) return@mapNotNull null // Abzüge sind keine Zutaten
        var name = line.substring(0, price.range.first).replace(OcrArticle, "").trim()
        var amount: Double? = null
        var unit = ""
        // „Name 2 x 4,45“ (Menge aus der verbundenen Preiszeile): Menge übernehmen, nicht im Namen lassen
        OcrTrailingCount.find(name)?.let { c ->
            amount = c.groupValues[1].toDouble()
            name = name.removeRange(c.range).trim()
        }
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

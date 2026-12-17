/*
 * Liest getippte Kassenbon-Zeilen und prüft sie Posten für Posten.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.Ingredients.formatIngredient
import de.oscar.tagesplan.kueche.logik.Ingredients.parseIngredient
import de.oscar.tagesplan.kueche.logik.MealCosts.formatCents
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents

/**
 * Ein Posten eines Kassenbons.
 *
 * @property item Zutat
 * @property cents Betrag in Cent
 */
data class ReceiptLine(val item: Ingredient, val cents: Int?)

/**
 * Prüfen der Posten Karte für Karte; [accepted] ist, was (ggf. bearbeitet) übernommen wurde.
 *
 * @property cards zu prüfende Posten
 * @property index laufende Nummer (ab 0)
 * @property accepted übernommene Posten
 */
data class ReceiptReview(val cards: List<ReceiptLine>, val index: Int = 0, val accepted: List<ReceiptLine> = emptyList()) {
    val current get() = cards.getOrNull(index)
    val remaining get() = cards.drop(index)
    val counter get() = "${index + 1} von ${cards.size}"
    val discarded get() = index - accepted.size
    /**
     * Übernimmt die aktuelle Karte.
     *
     * @param line Posten des Bons
     * @return neuer Stand
     */
    fun accept(line: ReceiptLine) = copy(index = index + 1, accepted = accepted + line)
    /**
     * Verwirft die aktuelle Karte.
     *
     * @return neuer Stand
     */
    fun discard() = copy(index = index + 1)
}

/** Liest getippte Kassenbon-Zeilen und prüft sie Posten für Posten. */
object ReceiptParser {
    /** Name und Preis einer Zeile */
    private val ReceiptPrice = Regex("^(.*?)\\s+(\\d{1,4}[.,]\\d{2})\\s*(?:€|EUR)?(?:\\s+[A-Z])?$")

    /** Zeilen, die kein Posten sind */
    private val ReceiptSkip = Regex("^(summe|total|gesamt|zu zahlen|ec\\b|bar\\b|karte|mwst|rückgeld)", RegexOption.IGNORE_CASE)

    /** So lange fliegt eine bestätigte oder verworfene Karteikarte hinaus. */
    const val CARD_OUT_MS = 220

    /**
     * Eine Zeile je Posten, z. B. „500 g Nudeln 1,29“; Preis optional, Summenzeilen werden übergangen.
     *
     * @param text Text
     * @return Posten
     */
    fun parseReceipt(text: String): List<ReceiptLine> = text.lines().map(String::trim)
        .filter { it.isNotEmpty() && !ReceiptSkip.containsMatchIn(it) }
        .mapNotNull { line ->
            val m = ReceiptPrice.matchEntire(line)
            val item = parseIngredient(m?.groupValues?.get(1) ?: line) ?: return@mapNotNull null
            ReceiptLine(item, m?.let { parseCents(it.groupValues[2]) })
        }

    /**
     * Zurück in die Eingabezeile, z. B. „500 g Nudeln 1,29“.
     *
     * @param line Posten des Bons
     * @return Text
     */
    fun receiptText(line: ReceiptLine) = formatIngredient(line.item) + (line.cents?.let { " " + formatCents(it) } ?: "")
}

/*
 * Vorrat: Mengen abbuchen, auffüllen und Mangel erkennen.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.kueche.logik.Ingredients.convertAmount
import de.oscar.tagesplan.kueche.logik.Ingredients.key
import de.oscar.tagesplan.kueche.logik.Ingredients.pantryIndex
import java.time.LocalTime
import java.util.Locale

/** Vorrat: Mengen abbuchen, auffüllen und Mangel erkennen. */
object Pantry {
    /** So viele Rezepte sollen kochbereit sein */
    const val DEFAULT_READY_THRESHOLD = 2

    /** Uhrzeit der Einkaufs-Erinnerung, wenn nichts eingestellt ist */
    val DefaultKitchenReminder: LocalTime = LocalTime.of(16, 0)

    /**
     * Menge, mit der gerechnet wird: „leer“ = 0, „viel“ = genug (null), sonst die Zahl.
     *
     * @param i Zutat
     * @return Menge oder null
     */
    fun effectiveAmount(i: Ingredient): Double? = when (i.stock) {
        Stock.Empty -> 0.0
        Stock.Plenty -> null
        else -> i.amount
    }

    /**
     * Standardsache unter ihrer Mindestmenge (oder von Hand auf wenig/leer gesetzt).
     *
     * @param i Zutat
     * @return true, wenn knapp
     */
    fun isLow(i: Ingredient): Boolean = i.staple && when (i.stock) {
        Stock.Empty, Stock.Low -> true
        Stock.Plenty -> false
        null -> i.amount != null && (i.amount <= 1e-9 || (i.minimum != null && i.amount < i.minimum - 1e-9))
    }

    /**
     * Nachkaufen: knappe Standardsachen, Menge bis zur Mindestmenge (bei wenig/leer die ganze Mindestmenge).
     *
     * @param pantry Vorrat
     * @return nachzukaufende Posten
     */
    fun restockList(pantry: List<Ingredient>): List<Ingredient> = pantry.filter(::isLow).map { i ->
        val need = when {
            i.minimum == null -> null
            i.stock == null && i.amount != null -> i.minimum - i.amount
            else -> i.minimum
        }
        Ingredient(i.name, need?.takeIf { it > 1e-9 }, i.unit)
    }

    /**
     * Standardsachen, die in [after] knapp sind und es in [before] noch nicht waren (dann kommt eine Benachrichtigung).
     *
     * @param before Stand davor
     * @param after Stand danach
     * @return neu knappe Zutaten
     */
    fun newlyLow(before: List<Ingredient>, after: List<Ingredient>): List<Ingredient> =
        after.filter { a -> isLow(a) && before.none { key(it.name) == key(a.name) && isLow(it) } }

    /**
     * Stand einer Zutat von Hand setzen; „leer“ setzt auch die Zahl auf 0.
     *
     * @param pantry Vorrat
     * @param name Name
     * @param stock von Hand gesetzter Stand
     * @return geänderter Vorrat
     */
    fun setStock(pantry: List<Ingredient>, name: String, stock: Stock?): List<Ingredient> = pantry.map {
        if (key(it.name) != key(name)) it
        else it.copy(stock = stock, amount = if (stock == Stock.Empty && it.amount != null) 0.0 else it.amount)
    }

    /**
     * Zutat im Vorrat ersetzen (Bearbeiten), gefunden über den alten Namen.
     *
     * @param pantry Vorrat
     * @param oldName bisheriger Name
     * @param item Zutat
     * @return geänderter Vorrat
     */
    fun replaceInPantry(pantry: List<Ingredient>, oldName: String, item: Ingredient): List<Ingredient> =
        pantry.map { if (key(it.name) == key(oldName)) item else it }

    /**
     * Gekocht: die verwendeten Mengen vom Vorrat abziehen (passende Zutat, Einheit umgerechnet), nie unter 0. Zutaten ohne
     * Zahl im Vorrat oder in unvereinbarer Einheit bleiben unverändert ([notDeductible] nennt sie).
     *
     * @param pantry Vorrat
     * @param used verwendete Mengen
     * @return Vorrat nach dem Kochen
     */
    fun cook(pantry: List<Ingredient>, used: List<Ingredient>): List<Ingredient> = used.fold(pantry) { acc, use ->
        val i = pantryIndex(acc, use.name)
        val have = acc.getOrNull(i) ?: return@fold acc
        if (use.amount == null || have.amount == null || have.stock == Stock.Empty) return@fold acc
        val minus = convertAmount(use.amount, use.unit, have.unit) ?: return@fold acc
        acc.toMutableList().also { it[i] = have.copy(amount = (Math.round((have.amount - minus) * 1000) / 1000.0).coerceAtLeast(0.0)) }
    }

    /**
     * Schrittweite für Plus/Minus beim Anpassen einer Menge.
     *
     * @param unit Einheit
     * @return Schrittweite
     */
    fun amountStep(unit: String): Double = when (unit.lowercase(Locale.GERMAN)) {
        "g", "ml" -> 25.0
        "kg", "l" -> 0.1
        else -> 1.0
    }

    /**
     * Menge um [steps] Schritte ändern, nie unter 0, auf die Schrittweite gerundet.
     *
     * @param amount Menge
     * @param unit Einheit
     * @param steps Anzahl Schritte, negativ = weniger
     * @return neue Menge
     */
    fun adjustAmount(amount: Double, unit: String, steps: Int): Double {
        val step = amountStep(unit)
        return Math.round(((Math.round((amount + steps * step) / step) * step).coerceAtLeast(0.0)) * 1000) / 1000.0
    }

    /**
     * Fügt [item] hinzu: gleiche Zutat und Einheit → Mengen zusammen (bei [max] die größere), sonst ersetzt bzw. neu.
     *
     * @param list bisherige Liste
     * @param item Zutat
     * @param max Höchstwert
     * @return neue Liste
     */
    internal fun addTo(list: List<Ingredient>, item: Ingredient, max: Boolean = false): List<Ingredient> {
        val i = list.indexOfFirst { key(it.name) == key(item.name) }
        if (i < 0) return list + item
        val old = list[i]
        val merged = when {
            old.unit != item.unit || old.amount == null || item.amount == null -> item
            max -> old.copy(amount = maxOf(old.amount, item.amount))
            else -> old.copy(amount = old.amount + item.amount)
        }
        return list.toMutableList().also { it[i] = merged }
    }

    /**
     * Gekauftes in den Vorrat (abgehakte Einkaufsliste, Eingabe von Hand). Gleiche Zutat und Einheit → Mengen zusammen
     * (ein „leer“ zählt als 0); der von Hand gesetzte Stand gilt danach nicht mehr, Standardsache und Mindestmenge bleiben.
     * Vorbereitet für den Kassenbon-Scan: die geprüften Posten des Prüf-Bildschirms gehen ebenfalls hierüber.
     *
     * @param pantry Vorrat
     * @param items Zutaten
     * @return neuer Vorrat
     */
    fun addToPantry(pantry: List<Ingredient>, items: List<Ingredient>): List<Ingredient> = items.fold(pantry) { acc, bought ->
        val i = pantryIndex(acc, bought.name)
        if (i < 0) return@fold acc + bought.copy(stock = null)
        val old = acc[i]
        val converted = bought.amount?.let { convertAmount(it, bought.unit, old.unit) }
        val item = if (converted == null) bought else bought.copy(amount = converted, unit = old.unit)
        val base = if (old.stock == Stock.Empty) 0.0 else old.amount
        val merged = when {
            item.amount == null -> old.copy(stock = null)
            old.unit != item.unit || base == null -> old.copy(amount = item.amount, unit = item.unit, stock = null)
            else -> old.copy(amount = base + item.amount, stock = null)
        }
        acc.toMutableList().also { it[i] = merged }
    }

    /**
     * Entfernt eine aufgebrauchte Zutat.
     *
     * @param pantry Vorrat
     * @param name Name
     * @return Vorrat ohne sie
     */
    fun usedUp(pantry: List<Ingredient>, name: String) = pantry.filter { key(it.name) != key(name) }
}

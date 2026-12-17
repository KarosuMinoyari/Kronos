/*
 * Preise, Währung und Kosten der Mahlzeiten.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.kueche.logik.Pantry.effectiveAmount
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/** [cents] = Summe der bekannten Zutaten (null = keine bekannt), [unknown] = Zutaten ohne Preis oder Menge. */
data class MealCost(val cents: Int?, val unknown: List<String>)

/** Währungszeichen der Küche (Optionen → Küche, Standard €); wird beim Start aus dem Speicher gesetzt. */
object Currency {
    @Volatile var symbol: String = "€"
    val options = listOf("€", "$", "£", "CHF", "¥", "kr", "zł")
}

/** Eine gegessene Mahlzeit. [cents] null = Preis unbekannt; [used] = tatsächlich vom Vorrat Abgezogenes (für die Rücknahme). */
data class MealRecord(
    val day: LocalDate,
    val meal: Meal,
    val away: Boolean,
    val cents: Int?,
    val unknown: Int = 0,
    val dish: String? = null,
    val used: List<Ingredient> = emptyList(),
    val kcal: Int? = null,
    val facts: Facts? = null,
    /** Uhrzeit des Eintrags (ältere haben keine) und ob er nachträglich geändert wurde (seit 1.42.0). */
    val time: java.time.LocalTime? = null,
    val edited: Boolean = false,
    /** Auswärts: Gewicht der Portion in g (optional); der Name des Gerichts steht in [dish]. */
    val grams: Int? = null,
    /** Gegessene Zutaten (seit 1.45.0); [used] ist nur, was davon wirklich vom Vorrat abging. */
    val eaten: List<Ingredient> = emptyList(),
)

data class MonthCost(val month: YearMonth, val away: Int, val cooked: Int, val incomplete: Int, val snacks: Int = 0) {
    val total get() = away + cooked + snacks
}

/** Preise, Währung und Kosten der Mahlzeiten. */
object MealCosts {
    fun priceKey(name: String, unit: String) = name.trim().lowercase() + "|" + baseUnit(unit).first

    /** Cent je Grundeinheit aus einem Einkauf (ohne Menge = ein Stück). */
    fun unitPrice(item: Ingredient, cents: Int): Double = cents / ((item.amount?.takeIf { it > 0 } ?: 1.0) * baseUnit(item.unit).second)

    fun mealCost(used: List<Ingredient>, prices: Map<String, Double>): MealCost {
        var sum = 0.0
        var known = 0
        val unknown = mutableListOf<String>()
        used.filter { it.amount == null || it.amount > 0 }.forEach { i ->
            val price = prices[priceKey(i.name, i.unit)]
            if (price == null || i.amount == null) unknown += i.name
            else {
                sum += price * i.amount * baseUnit(i.unit).second
                known++
            }
        }
        return MealCost(if (known == 0) null else Math.round(sum).toInt(), unknown)
    }

    /** „3“, „3,5“, „3,50“ → Cent; sonst null. */
    fun parseCents(text: String): Int? =
        Regex("(\\d{1,4})(?:[.,](\\d{0,2}))?").matchEntire(text.trim())?.let { m ->
            m.groupValues[1].toInt() * 100 + m.groupValues[2].padEnd(2, '0').toInt()
        }

    /** „3,50“ ohne Währung (für Eingabefelder). */
    fun formatCents(cents: Int) = "${cents / 100},${(cents % 100).toString().padStart(2, '0')}"

    fun formatEuro(cents: Int) = formatCents(cents) + " " + Currency.symbol

    /** Was [cook] wirklich abgezogen hat (Vorrat vorher minus nachher). */
    fun deducted(before: List<Ingredient>, after: List<Ingredient>): List<Ingredient> = before.zip(after).mapNotNull { (a, b) ->
        val d = (a.amount ?: return@mapNotNull null) - (b.amount ?: return@mapNotNull null)
        if (d > 0) Ingredient(a.name, d, a.unit) else null
    }

    /** Monatssummen, neuester zuerst. [MonthCost.incomplete] zählt Mahlzeiten mit unbekanntem (Teil-)Preis. */
    fun monthCosts(records: List<MealRecord>, snacks: List<Snack> = emptyList()): List<MonthCost> =
        (records.map { YearMonth.from(it.day) } + snacks.map { YearMonth.from(it.day) }).distinct().map { month ->
            val r = records.filter { YearMonth.from(it.day) == month }
            MonthCost(
                month,
                r.filter { it.away }.sumOf { it.cents ?: 0 },
                r.filter { !it.away }.sumOf { it.cents ?: 0 },
                r.count { it.cents == null || it.unknown > 0 },
                snacks.filter { YearMonth.from(it.day) == month }.sumOf { it.cents },
            )
        }.sortedByDescending { it.month }

    /** Füllstand einer Standardsache zur Mindestmenge (0..1) für den Balken; null = kein Balken. „viel“ gilt als voll. */
    fun stapleShare(item: Ingredient): Float? {
        val minimum = item.minimum?.takeIf { item.staple && it > 0 } ?: return null
        if (item.stock == Stock.Plenty) return 1f
        val amount = effectiveAmount(item) ?: return null
        return (amount / minimum).toFloat().coerceIn(0f, 1f)
    }

    /** Grundeinheit und Faktor: kg→g, l→ml, alles andere bleibt (auch ohne Einheit). */
    private fun baseUnit(unit: String): Pair<String, Double> = when (unit.lowercase()) {
        "kg" -> "g" to 1000.0
        "l" -> "ml" to 1000.0
        else -> unit.lowercase() to 1.0
    }
}

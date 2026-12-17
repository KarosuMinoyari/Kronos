/*
 * Zutaten: Modell, Einheiten, Umrechnung, Eingabe und Anzeige.
 */
package de.oscar.tagesplan.kueche.logik

import java.util.Locale

/**
 * Zutat im Vorrat, in einem Rezept oder auf der Einkaufsliste. [amount] null = Menge egal („vorhanden“).
 * Nur im Vorrat (seit 1.32.0): [stock] von Hand gesetzter Stand (überstimmt die Zahl, wenn sie nicht mehr stimmt),
 * [staple] Standardsache, die immer da sein soll, [minimum] ihre Mindestmenge (gleiche Einheit).
 *
 * @property name Name
 * @property amount Menge
 * @property unit Einheit
 * @property stock von Hand gesetzter Stand
 * @property staple true = Standardsache mit Mindestmenge
 * @property minimum Mindestmenge
 * @property category Kategorie
 */
data class Ingredient(
    val name: String,
    val amount: Double? = null,
    val unit: String = "",
    val stock: Stock? = null,
    val staple: Boolean = false,
    val minimum: Double? = null,
    val category: String = "",
)

/**
 * Von Hand gesetzter Stand einer Zutat im Vorrat. Namen nie ändern (gespeichert).
 *
 * @property label Beschriftung
 */
enum class Stock(val label: String) { Plenty("viel"), Low("wenig"), Empty("leer") }

/** Zutaten: Modell, Einheiten, Umrechnung, Eingabe und Anzeige. */
object Ingredients {
    /** Erkannte Einheiten */
    private val Units = listOf("g", "kg", "ml", "l", "EL", "TL", "Stk", "Scheibe", "Scheiben", "Prise", "Dose", "Dosen", "Pck", "Bund", "Glas")

    /** Schreibweisen, die als „Toast“ gelten */
    private val ToastNames = setOf("toastbrot", "buttertoast", "sandwichtoast")

    /** Zahl mit optionaler Einheit, z. B. „250 g“ */
    private val AmountText = Regex("(\\d+(?:[.,]\\d+)?)\\s*(\\p{L}*)\\.?")

    /**
     * Vergleichsschlüssel eines Namens.
     *
     * @param name Name
     * @return Name klein ohne Randleerzeichen
     */
    internal fun key(name: String) = name.trim().lowercase(Locale.GERMAN)

    /**
     * [amount] in [from] umgerechnet nach [to]; null, wenn die Einheiten nicht zusammenpassen (z. B. Pck und Scheiben).
     *
     * @param amount Menge
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     * @return Menge oder null
     */
    fun convertAmount(amount: Double, from: String, to: String): Double? {
        val (a, fa) = countUnit(from)
        val (b, fb) = countUnit(to)
        return if (a == b) Math.round(amount * fa / fb * 1000) / 1000.0 else null
    }

    /**
     * Stelle der Zutat im Vorrat: erst der genaue Name, sonst der angeglichene; -1 = nicht da.
     *
     * @param pantry Vorrat
     * @param name Name
     * @return Index oder -1
     */
    fun pantryIndex(pantry: List<Ingredient>, name: String): Int =
        pantry.indexOfFirst { key(it.name) == key(name) }.takeIf { it >= 0 } ?: pantry.indexOfFirst { stockName(it.name) == stockName(name) }

    /**
     * Verwendete Zutaten, die sich nicht abbuchen lassen, mit Grund (für den Hinweis beim Eintragen).
     *
     * @param pantry Vorrat
     * @param used verwendete Mengen
     * @return Meldungstexte
     */
    fun notDeductible(pantry: List<Ingredient>, used: List<Ingredient>): List<String> = used.mapNotNull { u ->
        val amount = u.amount?.takeIf { it > 0 } ?: return@mapNotNull null
        val have = pantry.getOrNull(pantryIndex(pantry, u.name)) ?: return@mapNotNull "${u.name} (nicht im Vorrat)"
        when {
            have.amount == null -> "${u.name} (Vorrat ohne Menge)"
            convertAmount(amount, u.unit, have.unit) == null -> "${u.name} (Vorrat in ${have.unit.ifEmpty { "Stück" }})"
            else -> null
        }
    }

    /**
     * „250 g Nudeln“, „3 Eier“, „Milch“, „0,5 l Milch“ → Zutat. null bei leerem Text.
     *
     * @param text Text
     * @return Zutat oder null
     */
    fun parseIngredient(text: String): Ingredient? {
        val parts = text.trim().split(Regex("\\s+")).filter { it.isNotEmpty() }
        if (parts.isEmpty()) return null
        val amount = parts[0].replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return Ingredient(parts.joinToString(" "))
        val unit = parts.getOrNull(1)?.let { u -> Units.firstOrNull { it.equals(u, ignoreCase = true) } }
        val name = parts.drop(if (unit != null) 2 else 1).joinToString(" ")
        return if (name.isEmpty()) Ingredient(parts.joinToString(" ")) else Ingredient(name, amount, unit.orEmpty())
    }

    /**
     * Zutat aus den zwei Feldern des Rezept-Editors: Name und Menge („250 g“, „250g“, „2“, leer = ohne Menge).
     * null, wenn die Menge nicht lesbar ist oder die Einheit nicht zu [Units] gehört.
     *
     * @param name Name
     * @param amount Mengenfeld als Text
     * @return Zutat oder null
     */
    fun ingredientFrom(name: String, amount: String): Ingredient? {
        if (amount.isBlank()) return Ingredient(name.trim())
        val m = AmountText.matchEntire(amount.trim()) ?: return null
        val number = m.groupValues[1].replace(',', '.').toDouble().takeIf { it > 0 } ?: return null
        val typed = m.groupValues[2]
        val unit = if (typed.isEmpty()) "" else Units.firstOrNull { it.equals(typed, ignoreCase = true) } ?: return null
        return Ingredient(name.trim(), number, unit)
    }

    /**
     * Menge ohne überflüssige Nachkommastellen.
     *
     * @param a Zahl
     * @return Text
     */
    fun formatAmount(a: Double): String = if (a == Math.floor(a)) a.toLong().toString() else "%.2f".format(Locale.GERMAN, a).trimEnd('0').trimEnd(',')

    /**
     * Zutat als Anzeigetext.
     *
     * @param i Zutat
     * @return Text
     */
    fun formatIngredient(i: Ingredient): String =
        listOfNotNull(i.amount?.let(::formatAmount), i.unit.ifEmpty { null }, i.name).joinToString(" ")

    /**
     * Grundeinheit und Faktor: Stück und Scheiben zählen gleich, kg→g, l→ml.
     *
     * @param unit Einheit
     * @return Grundeinheit und Faktor
     */
    private fun countUnit(unit: String): Pair<String, Double> = when (val u = unit.trim().lowercase(Locale.GERMAN)) {
        "kg" -> "g" to 1000.0
        "l" -> "ml" to 1000.0
        "", "stk", "scheibe", "scheiben" -> "stk" to 1.0
        "dosen" -> "dose" to 1.0
        else -> u to 1.0
    }

    /**
     * Name zum Abgleichen: ohne vorangestelltes „Scheiben“ (ältere Einträge) und mit „Toastbrot“ = „Toast“.
     *
     * @param name Name
     * @return Vergleichsname
     */
    private fun stockName(name: String) = key(name).removePrefix("scheiben ").removePrefix("scheibe ").let { if (it in ToastNames) "toast" else it }
}

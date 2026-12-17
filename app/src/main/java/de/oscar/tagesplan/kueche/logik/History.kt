/*
 * Verlauf: Mahlzeiten nachträglich ändern.
 */
/* Mahlzeiten-Verlauf (seit 1.42.0): alle Einträge nach Tagen, nachträglich änderbar. Reine Logik, Vorrat-Korrektur inklusive. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.kueche.logik.MealCosts.deducted
import de.oscar.tagesplan.kueche.logik.Pantry.addToPantry
import de.oscar.tagesplan.kueche.logik.Pantry.cook
import java.time.LocalDate
import java.time.LocalTime

/**
 * Eine Zeile des Verlaufs: entweder eine Mahlzeit ([record]) oder ein Snack ([snack]).
 *
 * @property day betroffener Tag
 * @property time Uhrzeit
 * @property kind Art
 * @property detail Zusatztext
 * @property kcal Kalorien
 * @property cents Betrag in Cent
 * @property edited true = nachträglich geändert
 * @property record Mahlzeit, null = Snack-Zeile
 * @property snack Snack, null = Mahlzeit-Zeile
 */
data class HistoryRow(
    val day: LocalDate,
    val time: LocalTime?,
    val kind: String,
    val detail: String,
    val kcal: Int?,
    val cents: Int?,
    val edited: Boolean,
    val record: MealRecord? = null,
    val snack: Snack? = null,
)

/**
 * Vorrat nach einer Änderung: die alte Menge zurückbuchen, die neue abziehen (nie unter null); [used] ist das wirklich Abgezogene.
 *
 * @property pantry Vorrat
 * @property used verwendete Mengen
 */
data class Recook(val pantry: List<Ingredient>, val used: List<Ingredient>)

/** Verlauf: Mahlzeiten nachträglich ändern. */
object MealLog {
    /**
     * Alle Einträge, neueste zuerst (Tag, dann Uhrzeit).
     *
     * @param records eingetragene Mahlzeiten
     * @param snacks eingetragene Snacks
     * @return Zeilen
     */
    fun historyRows(records: List<MealRecord>, snacks: List<Snack>): List<HistoryRow> =
        (records.map {
            HistoryRow(it.day, it.time, it.meal.title, (it.dish ?: if (it.away) "auswärts" else "selbst gekocht") + (it.grams?.let { g -> " · $g g" } ?: ""), it.kcal, it.cents, it.edited, record = it)
        } + snacks.map {
            HistoryRow(it.day, it.time, "Snack", "", it.kcal, it.cents, it.edited, snack = it)
        }).sortedWith(compareByDescending<HistoryRow> { it.day }.thenByDescending { sortTime(it) })

    /**
     * Bucht die alte Menge zurück und die neue ab.
     *
     * @param pantry Vorrat
     * @param oldUsed bisher abgebuchte Mengen
     * @param newAmounts neue Mengen, null = nichts abbuchen
     * @return Vorrat und wirklich abgezogene Mengen
     */
    fun recook(pantry: List<Ingredient>, oldUsed: List<Ingredient>, newAmounts: List<Ingredient>?): Recook {
        val back = if (oldUsed.isEmpty()) pantry else addToPantry(pantry, oldUsed)
        if (newAmounts == null) return Recook(back, emptyList())
        val after = cook(back, newAmounts)
        return Recook(after, deducted(back, after))
    }

    /**
     * Den Nährwert-Eintrag zu einer Mahlzeit entfernen (erster mit gleichem Tag und Namen).
     *
     * @param cooked gekochte Mahlzeiten
     * @param day betroffener Tag
     * @param name Name, null = keiner
     * @return Protokoll ohne den Eintrag
     */
    fun removeCooked(cooked: List<CookedMeal>, day: LocalDate, name: String?): List<CookedMeal> {
        val i = cooked.indexOfFirst { it.day == day && it.name == name }
        return if (i < 0) cooked else cooked.filterIndexed { k, _ -> k != i }
    }

    /**
     * „TT.MM.JJJJ“ (Punkt oder Strich, Jahr zwei- oder vierstellig) → Datum; sonst null.
     *
     * @param text Text
     * @return Datum oder null
     */
    fun parseDay(text: String): LocalDate? {
        val m = Regex("(\\d{1,2})[.\\-/](\\d{1,2})[.\\-/](\\d{2}|\\d{4})").matchEntire(text.trim()) ?: return null
        val year = m.groupValues[3].toInt().let { if (it < 100) 2000 + it else it }
        return runCatching { LocalDate.of(year, m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
    }

    /**
     * Datum als „TT.MM.JJJJ“.
     *
     * @param day betroffener Tag
     * @return Text
     */
    fun formatDay(day: LocalDate) = "%02d.%02d.%d".format(day.dayOfMonth, day.monthValue, day.year)

    /**
     * Ohne Uhrzeit sortiert die Mahlzeit nach einer üblichen Zeit.
     *
     * @param row Zeile
     * @return Uhrzeit
     */
    private fun sortTime(row: HistoryRow): LocalTime = row.time ?: when (row.record?.meal) {
        Meal.Breakfast -> LocalTime.of(7, 0)
        Meal.Lunch -> LocalTime.of(12, 30)
        Meal.Dinner -> LocalTime.of(19, 0)
        null -> LocalTime.of(15, 0)
    }
}

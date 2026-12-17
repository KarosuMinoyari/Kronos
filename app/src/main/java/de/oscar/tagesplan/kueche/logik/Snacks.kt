/*
 * Snacks und Monatsbudget.
 *
 * Snacks (seit 1.42.0): Kleinigkeiten zwischendurch, nur Kalorien und Preis (kein Vorrat-Abzug). Monatsbudget fürs Essen. */
package de.oscar.tagesplan.kueche.logik

import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/**
 * [time] null = Uhrzeit unbekannt (Nachtrag ohne Uhrzeit); [edited] = nachträglich geändert.
 *
 * @property id eindeutige ID
 * @property day betroffener Tag
 * @property kcal Kalorien
 * @property cents Betrag in Cent
 * @property time Uhrzeit
 * @property edited true = nachträglich geändert
 */
data class Snack(val id: Long, val day: LocalDate, val kcal: Int, val cents: Int, val time: LocalTime? = null, val edited: Boolean = false)

/**
 * Ausgaben des Monats bis [day], getrennt nach selbst gekocht, auswärts und Snacks (Cent).
 *
 * @property cooked gekochte Mahlzeiten
 * @property away true = auswärts gegessen
 * @property snacks eingetragene Snacks
 */
data class MonthSpend(val cooked: Int, val away: Int, val snacks: Int) {
    val total get() = cooked + away + snacks
}

/**
 * Zwischenstand: [left] kann negativ sein; [forecast] null, wenn der Monat vorbei ist (letzter Tag).
 *
 * @property spend Ausgaben des Monats
 * @property budget Monatsbudget in Cent
 * @property left noch übrig in Cent
 * @property forecast Hochrechnung bis Monatsende, null = keine
 * @property share Anteil
 */
data class BudgetStatus(val spend: MonthSpend, val budget: Int, val left: Int, val forecast: Int?, val share: Float)

/** Snacks und Monatsbudget. */
object SnackBudget {
    /** So lange bleiben Snacks gespeichert (Verlauf und Recap) */
    const val SNACK_KEEP_DAYS = 400L

    /** So viele zuletzt eingetragene Snacks zur Schnellauswahl */
    const val SNACK_QUICK_PICKS = 5

    /** Monatsbudget, wenn nichts eingestellt ist (450) */
    const val DEFAULT_BUDGET_CENTS = 45000

    /** Ab diesem Anteil des Monatsbudgets kommt die Warnung. */
    const val BUDGET_ALERT_SHARE = 0.8

    /**
     * Snacks als Speichertext.
     *
     * @param snacks eingetragene Snacks
     * @return Text
     */
    fun encodeSnacks(snacks: List<Snack>) =
        snacks.joinToString("\n") { "${it.id}|${it.day}|${it.kcal}|${it.cents}|${it.time ?: ""}|${if (it.edited) 1 else 0}" }

    /**
     * Liest die Snacks; kaputte Zeilen fallen weg.
     *
     * @param text Text
     * @return Snacks
     */
    fun decodeSnacks(text: String): List<Snack> = text.lines().mapNotNull { line ->
        val p = line.split('|')
        runCatching {
            Snack(p[0].toLong(), LocalDate.parse(p[1]), p[2].toInt(), p[3].toInt(), p.getOrNull(4)?.takeIf { it.isNotEmpty() }?.let(LocalTime::parse), p.getOrNull(5) == "1")
        }.getOrNull()
    }

    /**
     * Ältere Snacks als [SNACK_KEEP_DAYS] Tage fallen weg.
     *
     * @param snacks eingetragene Snacks
     * @param today heutiges Datum
     * @return behaltene Snacks
     */
    fun pruneSnacks(snacks: List<Snack>, today: LocalDate) = snacks.filter { it.day.isAfter(today.minusDays(SNACK_KEEP_DAYS)) }

    /**
     * Kalorien der Snacks eines Tages.
     *
     * @param snacks eingetragene Snacks
     * @param day betroffener Tag
     * @return Summe
     */
    fun snackKcal(snacks: List<Snack>, day: LocalDate) = snacks.filter { it.day == day }.sumOf { it.kcal }

    /**
     * Zuletzt eingetragene, verschiedene Snacks (Kalorien und Preis gleich = einer), neueste zuerst.
     *
     * @param snacks eingetragene Snacks
     * @param n Anzahl bzw. Wert
     * @return Snacks
     */
    fun recentSnacks(snacks: List<Snack>, n: Int = SNACK_QUICK_PICKS): List<Snack> =
        snacks.sortedByDescending { it.id }.distinctBy { it.kcal to it.cents }.take(n)

    /**
     * Kosten der Snacks eines Zeitraums.
     *
     * @param snacks eingetragene Snacks
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     * @return Cent
     */
    fun snackCents(snacks: List<Snack>, from: LocalDate, to: LocalDate) =
        snacks.filter { !it.day.isBefore(from) && !it.day.isAfter(to) }.sumOf { it.cents }

    /**
     * Ausgaben des Monats nach Art.
     *
     * @param records eingetragene Mahlzeiten
     * @param snacks eingetragene Snacks
     * @param day betroffener Tag
     * @return Aufschlüsselung
     */
    fun monthSpend(records: List<MealRecord>, snacks: List<Snack>, day: LocalDate): MonthSpend {
        val first = day.withDayOfMonth(1)
        val month = records.filter { !it.day.isBefore(first) && !it.day.isAfter(day) }
        return MonthSpend(month.filter { !it.away }.sumOf { it.cents ?: 0 }, month.filter { it.away }.sumOf { it.cents ?: 0 }, snackCents(snacks, first, day))
    }

    /**
     * Ausgaben des Monats von [day] bis einschließlich [day]: gekocht, auswärts und Snacks zusammen.
     *
     * @param records eingetragene Mahlzeiten
     * @param snacks eingetragene Snacks
     * @param day betroffener Tag
     * @return Cent
     */
    fun monthSpent(records: List<MealRecord>, snacks: List<Snack>, day: LocalDate): Int = monthSpend(records, snacks, day).total

    /**
     * Bis Monatsende hochgerechnet: bisherige Ausgaben je Tag mal Tage des Monats.
     *
     * @param spent bisher ausgegeben in Cent
     * @param day betroffener Tag
     * @return Cent
     */
    fun budgetForecast(spent: Int, day: LocalDate): Int = Math.round(spent.toDouble() / day.dayOfMonth * YearMonth.from(day).lengthOfMonth()).toInt()

    /**
     * Ob die Warnschwelle erreicht ist.
     *
     * @param spent bisher ausgegeben in Cent
     * @param budget Monatsbudget in Cent
     * @return true, wenn erreicht
     */
    fun budgetReached(spent: Int, budget: Int) = budget > 0 && spent >= budget * BUDGET_ALERT_SHARE

    /**
     * Zwischenstand des Monatsbudgets.
     *
     * @param spend Ausgaben des Monats
     * @param budget Monatsbudget in Cent
     * @param day betroffener Tag
     * @return Stand mit Rest und Hochrechnung
     */
    fun budgetStatus(spend: MonthSpend, budget: Int, day: LocalDate): BudgetStatus = BudgetStatus(
        spend, budget, budget - spend.total,
        budgetForecast(spend.total, day).takeIf { day.dayOfMonth < YearMonth.from(day).lengthOfMonth() },
        if (budget <= 0) 0f else (spend.total.toFloat() / budget),
    )
}

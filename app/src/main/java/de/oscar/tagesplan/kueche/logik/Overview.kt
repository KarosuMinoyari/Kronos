/*
 * Kennzahlen der Küchen-Übersicht und des Wochen-Rückblicks.
 */
/** Küche-Übersicht und Wochen-Recap (seit 1.40.0): reine Logik auf Vorrat, Mahlzeiten-Protokoll und gekochten Gerichten. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.kueche.logik.NutritionRules.cookedKcal
import de.oscar.tagesplan.kueche.logik.NutritionRules.weekShares
import de.oscar.tagesplan.kueche.logik.Pantry.effectiveAmount
import de.oscar.tagesplan.kueche.logik.Pantry.isLow
import de.oscar.tagesplan.kueche.logik.SnackBudget.snackCents
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.temporal.TemporalAdjusters
import java.util.Locale
import kotlin.math.roundToInt

data class MealAverage(val kcal: Int?, val cents: Int?)

/** Preisvergleich einer Mahlzeitenart: auswärts gegen zuhause (Cent). */
data class MealCompare(val meal: Meal, val away: Int?, val home: Int?)

/** [saved] null = noch nicht berechenbar; [uncompared] selbst gekochte Mahlzeiten ohne Preis oder ohne Vergleich. */
data class WeekRecap(
    val monday: LocalDate,
    val away: Int,
    val cooked: Int,
    val incomplete: Int,
    val compare: List<MealCompare>,
    val saved: Int?,
    val uncompared: Int,
    /** Snacks der Woche in Cent: eigene Zeile bei den Ausgaben, nicht in den Mahlzeiten-Durchschnitten. */
    val snacks: Int = 0,
)

/** Kennzahlen der Küchen-Übersicht und des Wochen-Rückblicks. */
object OverviewStats {
    /** Häufig gebraucht: in mindestens so vielen gekochten Gerichten der letzten [FREQUENT_DAYS] Tage. */
    const val FREQUENT_MIN_MEALS = 3

    const val FREQUENT_DAYS = 14L

    /** Mangel, wenn der Bestand für weniger als so viele übliche Portionen reicht. */
    const val SHORT_PORTIONS = 2

    const val SHORTAGE_NAMES = 3

    const val DEFAULT_KCAL_GOAL = 2200

    /** Zeitraum der Durchschnitte in Tagen (Optionen → Küche). */
    const val DEFAULT_AVERAGE_DAYS = 30

    /** Das Wochen-Recap kommt sonntags, die Uhrzeit ist einstellbar. */
    val DefaultRecapTime: LocalTime = LocalTime.of(20, 0)

    /** Häufig gebrauchte Zutaten, bei denen Mangel herrscht: unter Mindestmenge, leer oder unter zwei üblichen Portionen. */
    fun shortages(pantry: List<Ingredient>, cooked: List<CookedMeal>, today: LocalDate): List<String> =
        cooked.filter { !it.day.isAfter(today) && it.day.isAfter(today.minusDays(FREQUENT_DAYS)) }
            .flatMap { m -> m.used.filter { it.amount == null || it.amount > 0 }.distinctBy { key(it.name) } }
            .groupBy { key(it.name) }
            .filterValues { it.size >= FREQUENT_MIN_MEALS }
            .mapNotNull { (name, uses) ->
                val have = pantry.firstOrNull { key(it.name) == name } ?: return@mapNotNull uses.first().name
                val amount = effectiveAmount(have)
                val usual = uses.filter { it.unit == have.unit }.mapNotNull { it.amount }.takeIf { it.isNotEmpty() }?.average()
                val short = isLow(have) || (amount != null && (amount <= 1e-9 || (usual != null && amount < SHORT_PORTIONS * usual - 1e-9)))
                have.name.takeIf { short }
            }

    fun shortageText(names: List<String>): String? = names.takeIf { it.isNotEmpty() }?.let {
        "Wenig " + it.take(SHORTAGE_NAMES).joinToString(", ") + (if (it.size > SHORTAGE_NAMES) " und weitere" else "") + ": Einkauf empfohlen"
    }

    /** Durchschnitt einer Mahlzeitenart über die letzten [days] Tage; ohne Daten null. */
    fun mealAverage(records: List<MealRecord>, meal: Meal, today: LocalDate, days: Int): MealAverage {
        val own = lastDays(records, today, days).filter { it.meal == meal }
        return MealAverage(averageOf(own.mapNotNull { it.kcal }), averageOf(own.mapNotNull { it.cents }))
    }

    fun weekStart(day: LocalDate): LocalDate = day.with(TemporalAdjusters.previousOrSame(DayOfWeek.MONDAY))

    /** Anteile am Wochenziel für die Kalenderwoche (Montag bis Sonntag) von [day]; am Montag beginnt sie bei null. */
    fun calendarWeekShares(
        meals: List<CookedMeal>,
        day: LocalDate,
        table: List<Food>,
        daily: Map<Nutrient, Double>,
        facts: Map<String, Facts> = emptyMap(),
        away: List<MealRecord> = emptyList(),
        kcalGoal: Int = DEFAULT_KCAL_GOAL,
    ): Map<Nutrient, Double> = weekShares(meals, weekStart(day).plusDays(6), table, daily, facts, away, kcalGoal)

    /** Recap einer Woche. Fehlt eine Seite des Vergleichs in der Woche, gilt der Durchschnitt der letzten [days] Tage. */
    fun weekRecap(records: List<MealRecord>, monday: LocalDate, days: Int, snacks: List<Snack> = emptyList()): WeekRecap {
        val end = monday.plusDays(6)
        val week = lastDays(records, end, 7)
        val past = lastDays(records, end, days)
        fun average(meal: Meal, away: Boolean): Int? {
            fun of(list: List<MealRecord>) = averageOf(list.filter { it.meal == meal && it.away == away }.mapNotNull { it.cents })
            return of(week) ?: of(past)
        }
        val compare = Meal.entries.map { MealCompare(it, average(it, true), average(it, false)) }
        val home = week.filter { !it.away }
        val savings = home.mapNotNull { r ->
            val outside = compare.first { it.meal == r.meal }.away
            if (outside == null || r.cents == null) null else outside - r.cents
        }
        return WeekRecap(
            monday,
            week.filter { it.away }.sumOf { it.cents ?: 0 },
            home.sumOf { it.cents ?: 0 },
            week.count { it.cents == null || it.unknown > 0 },
            compare,
            savings.takeIf { it.isNotEmpty() }?.sum(),
            home.size - savings.size,
            snackCents(snacks, monday, end),
        )
    }

    /** Nächster Sonntag um [time], echt nach [now]. */
    fun nextRecap(now: LocalDateTime, time: LocalTime): LocalDateTime {
        val sunday = now.toLocalDate().with(TemporalAdjusters.nextOrSame(DayOfWeek.SUNDAY)).atTime(time)
        return if (sunday.isAfter(now)) sunday else sunday.plusWeeks(1)
    }

    /** Ältere gekochte Einträge ohne Kalorien aus den abgezogenen Mengen ergänzen. */
    fun fillKcal(records: List<MealRecord>, table: List<Food>, facts: Map<String, Facts> = emptyMap()): List<MealRecord> =
        records.map { if (it.kcal == null && !it.away && (it.eaten.isNotEmpty() || it.used.isNotEmpty())) it.copy(kcal = cookedKcal(it.eaten.ifEmpty { it.used }, table, facts)) else it }

    /** Preisfelder rechnen bei Gramm und Milliliter je 100, sonst je Einheit. */
    fun priceAmount(unit: String): Double = if (unit.trim().lowercase() in setOf("g", "ml")) 100.0 else 1.0

    fun priceLabel(unit: String): String = "Preis pro " + if (priceAmount(unit) > 1) "100 ${unit.trim()}" else unit.trim().ifEmpty { "Stück" }

    private fun key(name: String) = name.trim().lowercase(Locale.GERMAN)

    private fun averageOf(values: List<Int>): Int? = if (values.isEmpty()) null else values.average().roundToInt()

    private fun lastDays(records: List<MealRecord>, end: LocalDate, days: Int) =
        records.filter { !it.day.isAfter(end) && it.day.isAfter(end.minusDays(days.toLong())) }
}

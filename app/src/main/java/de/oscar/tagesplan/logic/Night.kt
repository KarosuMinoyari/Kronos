package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.PlanBlock
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/* Tages-Rating zum Schlafengehen (seit 1.37.0): wann die Karte es zeigt und für welchen Tag. */

/** Ohne Block „Schlafen“ im Plan (z. B. Wochenplan-Vorlage) gilt diese Nacht. */
val NIGHT_DEFAULT_START: LocalTime = LocalTime.of(22, 0)
val NIGHT_DEFAULT_END: LocalTime = LocalTime.of(5, 45)
/** Deckkraft der Anzeige, damit sie nachts nicht blendet. */
const val NIGHT_ALPHA = 0.6f

/** [day] = der Tag, der gerade zu Ende geht, [since] = Beginn der Schlafenszeit. */
data class Night(val day: LocalDate, val since: LocalTime)

/**
 * Nacht bei [now], sonst null: von der Schlafenszeit bis kurz vor dem Ende des Schlafblocks (dort beginnt schon das
 * Frühstücks-Fenster). Jede Nacht nach dem Plan ihres Datums ([plans]: Wochentag, Datum, Vorlage, Abend-Wahl);
 * ein Tag ohne Block „Schlafen“ nimmt [NIGHT_DEFAULT_START] bis [NIGHT_DEFAULT_END]. Beginnt der Schlafblock erst nach
 * Mitternacht, gehört er zum Vortag.
 */
fun nightAt(plans: DayPlans, now: LocalDateTime): Night? {
    val span = lastSleepSpan(plans, now) { date ->
        SleepSpan(date.atTime(NIGHT_DEFAULT_START), date.plusDays(1).atTime(NIGHT_DEFAULT_END), null)
    } ?: return null
    if (!now.isBefore(span.to.minusMinutes(Meal.Breakfast.padMinutes.toLong()))) return null
    val day = span.from.toLocalDate()
    return Night(if (span.from.hour < 12) day.minusDays(1) else day, span.from.toLocalTime())
}

/** Nacht bei jeden Tag gleichem [plan]. */
fun nightAt(plan: List<PlanBlock>, now: LocalDateTime): Night? = nightAt({ plan }, now)

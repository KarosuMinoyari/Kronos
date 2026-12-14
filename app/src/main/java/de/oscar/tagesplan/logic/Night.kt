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
 * Frühstücks-Fenster). Beginnt der Schlafblock erst nach Mitternacht, gehört er zum Vortag.
 */
fun nightAt(plan: List<PlanBlock>, now: LocalDateTime): Night? {
    val (start, end) = lastSleepWindow(plan, now) ?: run {
        var from = now.toLocalDate().atTime(NIGHT_DEFAULT_START)
        if (from.isAfter(now)) from = from.minusDays(1)
        from to from.toLocalDate().plusDays(1).atTime(NIGHT_DEFAULT_END)
    }
    if (!now.isBefore(end.minusMinutes(Meal.Breakfast.padMinutes.toLong()))) return null
    val day = start.toLocalDate()
    return Night(if (start.hour < 12) day.minusDays(1) else day, start.toLocalTime())
}

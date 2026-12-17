/*
 * Wann das Nacht-Rating gezeigt wird.
 *
 * Tages-Rating zum Schlafengehen (seit 1.37.0): wann die Karte es zeigt und für welchen Tag. */
package de.oscar.tagesplan.quests.logik

import de.oscar.tagesplan.global.logik.WakeRules.lastSleepSpan
import de.oscar.tagesplan.global.logik.SleepSpan
import de.oscar.tagesplan.global.logik.DayPlans
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.Meal
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * [day] = der Tag, der gerade zu Ende geht, [since] = Beginn der Schlafenszeit.
 *
 * @property day betroffener Tag
 * @property since Beginn
 */
data class Night(val day: LocalDate, val since: LocalTime)

/** Wann das Nacht-Rating gezeigt wird. */
object NightRatingRules {
    /** Ohne Block „Schlafen“ im Plan (z. B. Wochenplan-Vorlage) gilt diese Nacht. */
    val NIGHT_DEFAULT_START: LocalTime = LocalTime.of(22, 0)

    /** Ende der Nacht ohne Block „Schlafen“ */
    val NIGHT_DEFAULT_END: LocalTime = LocalTime.of(5, 45)

    /** Deckkraft der Anzeige, damit sie nachts nicht blendet. */
    const val NIGHT_ALPHA = 0.6f

    /**
     * Nacht bei [now], sonst null: von der Schlafenszeit bis kurz vor dem Ende des Schlafblocks (dort beginnt schon das
     * Frühstücks-Fenster). Jede Nacht nach dem Plan ihres Datums; ohne Block „Schlafen“ gilt
     * [NIGHT_DEFAULT_START] bis [NIGHT_DEFAULT_END]. Beginnt der Schlafblock erst nach Mitternacht, gehört er zum Vortag.
     *
     * @param plans Plan je Datum
     * @param now aktueller Zeitpunkt
     * @return Nacht oder null
     */
    fun nightAt(plans: DayPlans, now: LocalDateTime): Night? {
        val span = lastSleepSpan(plans, now) { date ->
            SleepSpan(date.atTime(NIGHT_DEFAULT_START), date.plusDays(1).atTime(NIGHT_DEFAULT_END), null)
        } ?: return null
        if (!now.isBefore(span.to.minusMinutes(Meal.Breakfast.padMinutes.toLong()))) return null
        val day = span.from.toLocalDate()
        return Night(if (span.from.hour < 12) day.minusDays(1) else day, span.from.toLocalTime())
    }

    /**
     * Nacht bei jeden Tag gleichem Plan.
     *
     * @param plan Blöcke des Tagesplans
     * @param now aktueller Zeitpunkt
     * @return Nacht oder null
     */
    fun nightAt(plan: List<PlanBlock>, now: LocalDateTime): Night? = nightAt({ plan }, now)
}

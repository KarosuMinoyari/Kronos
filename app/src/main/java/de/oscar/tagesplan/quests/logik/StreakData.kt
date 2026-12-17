/*
 * Daten für Streak-Kalender und Graph.
 */
package de.oscar.tagesplan.quests.logik

import de.oscar.tagesplan.global.logik.RatingRules.GRADE_B_MIN
import java.time.DayOfWeek
import java.time.LocalDate

/**
 * Ein Tag im Streak-Kalender: [lit] Flamme leuchtet (Note B oder besser), [rated] überhaupt bewertet, [future] noch nicht vorbei.
 *
 * @property day betroffener Tag
 * @property total Punktzahl bzw. Summe
 * @property future true = Tag liegt in der Zukunft
 */
data class StreakDay(val day: LocalDate, val total: Int?, val future: Boolean) {
    val rated get() = total != null
    val lit get() = total != null && total >= GRADE_B_MIN
}

/** Daten für Streak-Kalender und Graph. */
object StreakData {
    /** Tage, die die Streak-Ansicht zeigt (Wochen Montag bis Sonntag, aktuelle Woche zuletzt) und der Punkte-Graph. */
    const val STREAK_VIEW_WEEKS = 5

    /** So viele Tage zeigt der Punkte-Graph */
    const val RATING_GRAPH_DAYS = 30

    /**
     * Kalender der letzten [weeks] Wochen (Mo–So), aktuelle Woche zuletzt. Heute und später zählen als „noch offen“.
     *
     * @param today heutiges Datum
     * @param ratings Tagespunkte je Datum
     * @param weeks Anzahl Wochen
     * @return Tage von alt nach neu
     */
    fun streakCalendar(today: LocalDate, ratings: Map<LocalDate, Int>, weeks: Int = STREAK_VIEW_WEEKS): List<List<StreakDay>> {
        val monday = today.with(DayOfWeek.MONDAY).minusWeeks((weeks - 1).toLong())
        return List(weeks) { w ->
            List(7) { d ->
                val day = monday.plusDays(w * 7L + d)
                StreakDay(day, ratings[day], !day.isBefore(today))
            }
        }
    }

    /**
     * Tagespunkte der letzten [days] Tage bis gestern (ältester zuerst); null = nicht bewertet.
     *
     * @param today heutiges Datum
     * @param ratings Tagespunkte je Datum
     * @param days Anzahl Tage
     * @return Punkte je Tag
     */
    fun ratingSeries(today: LocalDate, ratings: Map<LocalDate, Int>, days: Int = RATING_GRAPH_DAYS): List<Int?> =
        List(days) { i -> ratings[today.minusDays((days - i).toLong())] }
}

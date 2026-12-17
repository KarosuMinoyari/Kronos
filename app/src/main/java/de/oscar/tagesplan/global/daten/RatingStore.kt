/*
 * Speichert Tagesbewertungen und Streak.
 */
package de.oscar.tagesplan.global.daten

import de.oscar.tagesplan.global.logik.DailyRules.countsAsQuest
import android.content.Context
import de.oscar.tagesplan.global.logik.DayInput
import de.oscar.tagesplan.global.logik.DayRating
import de.oscar.tagesplan.global.logik.QuestRules.blockQuest
import de.oscar.tagesplan.global.logik.RatingRules.after
import de.oscar.tagesplan.global.logik.RatingRules.daysToRate
import de.oscar.tagesplan.global.logik.RatingRules.rateDay
import de.oscar.tagesplan.global.logik.Streak
import de.oscar.tagesplan.global.logik.WakeRules.isAutoScored
import de.oscar.tagesplan.global.logik.WeekPlan
import de.oscar.tagesplan.global.logik.WeekRules.planFor
import java.time.LocalDate

/** So lange bleiben Morgen-Werte und Tagespunkte gespeichert (reicht für den 30-Tage-Graphen). */
const val RATING_HISTORY_DAYS = 40L

/**
 * Ein bewerteter Tag mit Aufschlüsselung.
 *
 * @property day betroffener Tag
 * @property rating Tagesbewertung
 */
data class RatedDay(val day: LocalDate, val rating: DayRating)

/**
 * Tages-Rating und Streak (SharedPreferences „rating“). Morgen-Werte des Weckers werden je Tag vermerkt;
 * bewertet wird jeder Tag nach seinem Ende, spätestens beim nächsten Öffnen von App oder Karte ([catchUp]).
 *
 * @property context Android-Context
 */
class RatingStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("rating", Context.MODE_PRIVATE)

    /**
     * Vom Wecker beim ersten „Aufstehen“: Verspätung und Bildschirmzeit der letzten Schlafzeit, gehören zu [day].
     *
     * @param day betroffener Tag
     * @param minutesLate Minuten nach der Weckzeit
     * @param screenMinutes Minuten mit eingeschaltetem Bildschirm, null = kein Block „Schlafen“ (dann zählt nur das Aufstehen)
     */
    fun recordMorning(day: LocalDate, minutesLate: Long, screenMinutes: Long?) {
        prefs.edit().putString("m:$day", "$minutesLate,${screenMinutes ?: ""}").apply()
    }

    /**
     * Liest die Morgen-Daten eines Tages.
     *
     * @param day betroffener Tag
     * @return Verspätung und Bildschirm-Minuten oder null
     */
    fun morning(day: LocalDate): Pair<Long, Long?>? =
        prefs.getString("m:$day", null)?.split(',')?.let { p -> p.getOrNull(0)?.toLongOrNull()?.let { it to p.getOrNull(1)?.toLongOrNull() } }

    val streak: Streak
        get() = Streak(
            count = prefs.getInt("streak", 0),
            lastRated = prefs.getString("lastRated", null)?.let(LocalDate::parse),
            graceWeek = prefs.getString("graceWeek", null),
        )

    /** Zuletzt bewerteter Tag (meist gestern), oder null. */
    val last: RatedDay?
        get() {
            val day = prefs.getString("lastDay", null)?.let(LocalDate::parse) ?: return null
            val p = prefs.getString("lastParts", null)?.split(',') ?: return null
            val n = p.mapNotNull(String::toIntOrNull)
            if (n.size < 4) return null
            return RatedDay(day, DayRating(n[0], n[1], n[2], n[3] == 1))
        }

    /**
     * Verlauf der Tagespunkte (seit 1.31.0 je bewertetem Tag gespeichert, [RATING_HISTORY_DAYS] Tage). Der vorher schon
     * gespeicherte letzte Tag zählt mit, ältere Tage vor 1.31.0 kennt die App nicht.
     *
     * @return Punkte je Datum
     */
    fun history(): Map<LocalDate, Int> {
        val days = prefs.all.mapNotNull { (k, v) ->
            if (!k.startsWith("d:")) return@mapNotNull null
            val day = runCatching { LocalDate.parse(k.drop(2)) }.getOrNull() ?: return@mapNotNull null
            (v as? Int)?.let { day to it }
        }.toMap()
        return last?.let { mapOf(it.day to it.rating.total) + days } ?: days
    }

    /**
     * Rating von [day] nach dem jetzigen Stand (auch vorläufig für den laufenden Tag).
     *
     * @param day betroffener Tag
     * @param history erledigte Quest-IDs je Tag
     * @param plans Speicher für den Tagesplan
     * @param base normaler Tagesplan
     * @param week Wochenplan
     * @return Bewertung des Tages
     */
    fun rate(
        day: LocalDate,
        history: Map<LocalDate, Set<String>> = QuestStore(context).history(),
        plans: PlanStore = PlanStore(context),
        base: List<PlanBlock> = plans.load(),
        week: WeekPlan? = plans.week(),
    ): DayRating {
        val done = history[day].orEmpty()
        // shortcut: nimmt den heutigen Tages- und Wochenplan auch für vergangene Tage; wurde der Plan seitdem geändert, zählt der neue.
        val checkable = week.planFor(base, day, plans.eveningChoice(day)).filter { it.points > 0 && !isAutoScored(it) }
        val morning = morning(day)
        return rateDay(
            DayInput(
                minutesLate = morning?.first,
                sleepScreenMinutes = morning?.second,
                blocksTotal = checkable.size,
                blocksDone = checkable.count { blockQuest(it).id in done },
                questsDone = done.count(::countsAsQuest),
            ),
        )
    }

    /** Tages-Rating zum Schlafengehen auf der Karte (Optionen → Sperrbildschirm), Standard an. */
    var nightOn: Boolean
        get() = prefs.getBoolean("nightOn", true)
        set(v) = prefs.edit().putBoolean("nightOn", v).apply()

    /**
     * Alle noch offenen Tage bis gestern bewerten (rückwirkend, auch wenn die App erst am nächsten Morgen geöffnet wird).
     *
     * @param today heutiges Datum
     */
    fun catchUp(today: LocalDate = LocalDate.now()) {
        var streak = streak
        val days = daysToRate(streak.lastRated, today)
        if (days.isEmpty()) return
        val history = QuestStore(context).history()
        val plans = PlanStore(context)
        val base = plans.load()
        val week = plans.week()
        var lastRated: RatedDay? = null
        val totals = mutableMapOf<LocalDate, Int>()
        days.forEach { day ->
            val rating = rate(day, history, plans, base, week)
            streak = streak.after(day, rating.total)
            lastRated = RatedDay(day, rating)
            totals[day] = rating.total
        }
        val edit = prefs.edit()
            .putInt("streak", streak.count)
            .putString("lastRated", streak.lastRated?.toString())
            .putString("graceWeek", streak.graceWeek)
        lastRated?.let { r ->
            edit.putString("lastDay", r.day.toString())
                .putString("lastParts", listOf(r.rating.rhythm, r.rating.blocks, r.rating.bonus, if (r.rating.rhythmMeasured) 1 else 0).joinToString(","))
        }
        totals.forEach { (day, total) -> edit.putInt("d:$day", total) }
        // Alte Morgen-Werte und Tagespunkte aufräumen.
        prefs.all.keys.filter { (it.startsWith("m:") || it.startsWith("d:")) && runCatching { LocalDate.parse(it.drop(2)) }.getOrNull()?.isBefore(today.minusDays(RATING_HISTORY_DAYS)) == true }
            .forEach { edit.remove(it) }
        edit.apply()
    }
}

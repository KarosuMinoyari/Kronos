package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.logic.DAILY_HISTORY_DAYS
import de.oscar.tagesplan.logic.DailyNeed
import de.oscar.tagesplan.logic.DailyQuest
import de.oscar.tagesplan.logic.DayFacts
import de.oscar.tagesplan.logic.Feature
import de.oscar.tagesplan.logic.Meal
import de.oscar.tagesplan.logic.QuestState
import de.oscar.tagesplan.logic.XpKind
import de.oscar.tagesplan.logic.blockQuest
import de.oscar.tagesplan.logic.breakfastDone
import de.oscar.tagesplan.logic.dailyQuest
import de.oscar.tagesplan.logic.drawDaily
import de.oscar.tagesplan.logic.isAutoScored
import de.oscar.tagesplan.logic.isDueOn
import de.oscar.tagesplan.logic.isLong
import de.oscar.tagesplan.logic.periodOn
import de.oscar.tagesplan.logic.rerollDaily
import de.oscar.tagesplan.logic.syncDaily
import de.oscar.tagesplan.logic.todoQuest
import de.oscar.tagesplan.logic.wakeBlock
import java.time.LocalDate

/** Die Tagesquests eines Tages und ob schon getauscht wurde. */
data class DailyDay(val date: LocalDate, val quests: List<DailyQuest>, val rerolled: Boolean)

/**
 * Tagesquests (SharedPreferences „daily“): beim ersten Öffnen des Tages gezogen und gespeichert, danach fest.
 * Merkt sich die Ziehungen der letzten [DAILY_HISTORY_DAYS] Tage gegen Wiederholungen und für die Sperrzeiten seltener Quests.
 */
class DailyStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("daily", Context.MODE_PRIVATE)

    private fun drawn(): Map<LocalDate, List<String>> = prefs.getString("drawn", null).orEmpty().lines().mapNotNull { line ->
        val f = line.split('\t')
        runCatching { LocalDate.parse(f[0]) to f.drop(1).filter(String::isNotEmpty) }.getOrNull()
    }.toMap()

    private fun saveDrawn(map: Map<LocalDate, List<String>>, today: LocalDate) {
        val keep = map.filterKeys { !it.isBefore(today.minusDays(DAILY_HISTORY_DAYS.toLong())) }
        prefs.edit().putString("drawn", keep.entries.joinToString("\n") { (d, ids) -> (listOf(d.toString()) + ids).joinToString("\t") }).apply()
    }

    /** Wann jede Quest zuletzt gezogen wurde (nur Tage vor [today]). */
    private fun last(today: LocalDate): Map<String, LocalDate> = buildMap {
        drawn().filterKeys { it.isBefore(today) }.toSortedMap().forEach { (d, ids) -> ids.forEach { put(it, d) } }
    }

    /** Tagesquests von [today]; beim ersten Aufruf des Tages gezogen. */
    fun day(today: LocalDate, plan: List<PlanBlock>): DailyDay {
        val available = available(context, today, plan)
        val stored = drawn()[today]?.mapNotNull(::dailyQuest)?.map { it.on(available) }
        if (stored != null && stored.isNotEmpty()) return DailyDay(today, stored, prefs.getString("rerolled", null) == today.toString())
        val quests = drawDaily(today, available, last(today))
        saveDrawn(drawn() + (today to quests.map { it.id }), today)
        return DailyDay(today, quests, false)
    }

    /** Einmal am Tag eine offene Quest tauschen; null = schon getauscht oder keine andere da. */
    fun reroll(today: LocalDate, plan: List<PlanBlock>, index: Int): DailyDay? {
        val current = day(today, plan)
        if (current.rerolled) return null
        val next = rerollDaily(current.quests, index, today, available(context, today, plan), last(today)) ?: return null
        saveDrawn(drawn() + (today to next.map { it.id }), today)
        prefs.edit().putString("rerolled", today.toString()).apply()
        return DailyDay(today, next, true)
    }
}

/** Was heute möglich ist: Wecker mit Aufstehen, Küche, Blöcke mit XP, eigene Aufgaben, längere Aufgaben. */
fun available(context: Context, today: LocalDate, plan: List<PlanBlock>): Set<DailyNeed> {
    val features = FeatureStore(context).load()
    val todos = TodoStore(context).load()
    return buildSet {
        if (AlarmStore(context).wakeActive && wakeBlock(PlanStore(context).templates()(today)) != null) add(DailyNeed.Alarm)
        if (features.isOn(Feature.Kitchen)) add(DailyNeed.Kitchen)
        if (plan.any { it.points > 0 && !isAutoScored(it) }) add(DailyNeed.Blocks)
        if (todos.any { !it.isMeal && it.isDueOn(today) }) add(DailyNeed.Tasks)
        if (todos.any { it.periodOn(today) != null }) add(DailyNeed.Long)
    }
}

/** Tagesstand für die automatischen Tagesquests. [plan] = Plan des Tages (mit Terminen). */
fun dayFacts(context: Context, quests: QuestState, today: LocalDate, plan: List<PlanBlock>): DayFacts {
    val done = quests.doneOn(today)
    val todos = TodoStore(context).load()
    val morning = RatingStore(context).morning(today)
    val blocks = plan.filter { it.points > 0 && !isAutoScored(it) }
    return DayFacts(
        breakfast = breakfastDone(quests, today),
        meals = Meal.entries.count { "todo:${it.todoId}" in done },
        cooked = MealStore(context).records.any { it.day == today && !it.away },
        minutesLate = morning?.first,
        sleepScreenMinutes = morning?.second,
        blocksDone = blocks.count { blockQuest(it).id in done },
        blocksTotal = blocks.size,
        tasksDone = todos.count { !it.isMeal && !it.isLong() && todoQuest(it).id in done },
        ownXp = quests.awards.filter { it.kind == XpKind.Own && it.day == today }.sumOf { it.base },
        longStepToday = TodoStore(context).progress.values.any { it.second == today },
    )
}

/**
 * Automatische Tagesquests und Bonus nachziehen und speichern, falls sich etwas geändert hat. Ohne Quests-Tab
 * (Funktion aus) gibt es keine Tagesquests. Gibt den aktuellen Stand zurück.
 */
fun syncDailyQuests(context: Context, today: LocalDate, plan: List<PlanBlock>, state: QuestState = QuestStore(context).load()): QuestState {
    if (!FeatureStore(context).load().isOn(Feature.Quests)) return state
    val daily = DailyStore(context).day(today, plan)
    val next = syncDaily(state, today, daily.quests, dayFacts(context, state, today, plan))
    if (next != state) QuestStore(context).save(next)
    return next
}

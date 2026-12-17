/*
 * Sammelt für die Tagesquests, was heute möglich ist und was schon passiert ist. Steht in app/, weil die Angaben aus
 * Wecker, Küche, Plan und Aufgaben kommen; die Regeln selbst sind in global/logik/DailyQuests.kt.
 */
package de.oscar.tagesplan.app

import android.content.Context
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.global.daten.FeatureStore
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.daten.RatingStore
import de.oscar.tagesplan.global.daten.TodoStore
import de.oscar.tagesplan.global.logik.DailyNeed
import de.oscar.tagesplan.global.logik.DayFacts
import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.QuestRules.blockQuest
import de.oscar.tagesplan.global.logik.QuestState
import de.oscar.tagesplan.global.logik.TaskRules.isDueOn
import de.oscar.tagesplan.global.logik.TaskRules.periodOn
import de.oscar.tagesplan.global.logik.TodoRules.breakfastDone
import de.oscar.tagesplan.global.logik.TodoRules.todoQuest
import de.oscar.tagesplan.global.logik.WakeRules.isAutoScored
import de.oscar.tagesplan.global.logik.WakeRules.wakeBlock
import de.oscar.tagesplan.global.logik.XpKind
import de.oscar.tagesplan.kueche.daten.MealStore
import java.time.LocalDate

/**
 * Was heute möglich ist.
 *
 * @param context Android-Context
 * @param today heutiges Datum
 * @param plan Plan des Tages
 * @return Voraussetzungen für Tagesquests
 */
fun availableNeeds(context: Context, today: LocalDate, plan: List<PlanBlock>): Set<DailyNeed> {
    val features = FeatureStore(context).load()
    val todos = TodoStore(context).load()
    return buildSet {
        if (AlarmStore(context).wakeActive && wakeBlock(PlanStore(context).templates()(today)) != null) add(DailyNeed.Alarm)
        if (features.isOn(Feature.Kitchen)) add(DailyNeed.Kitchen)
        if (plan.any { it.points > 0 && !isAutoScored(it) }) add(DailyNeed.Blocks)
        if (todos.any { !it.isMeal && isDueOn(it, today) }) add(DailyNeed.Tasks)
        if (todos.any { periodOn(it, today) != null }) add(DailyNeed.Long)
    }
}

/**
 * Tagesstand für die automatischen Tagesquests.
 *
 * @param context Android-Context
 * @param quests Punktestand
 * @param today heutiges Datum
 * @param plan Plan des Tages (mit Terminen)
 * @return Fakten des Tages
 */
fun dayFacts(context: Context, quests: QuestState, today: LocalDate, plan: List<PlanBlock>): DayFacts {
    val done = quests.doneOn(today)
    val todos = TodoStore(context)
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
        tasksDone = todos.load().count { !it.isMeal && todoQuest(it).id in done },
        ownXp = quests.awards.filter { it.kind == XpKind.Own && it.day == today }.sumOf { it.base },
        longStepToday = todos.progress.values.any { it.second == today },
    )
}

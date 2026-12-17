/*
 * Eigene Aufgaben mit Budgets: Abschnitt „Längere Aufgaben“ unter der To-do-Liste (TodoSection.kt) und der
 * Budget-Balken beider Abschnitte. Regeln in global/logik/Tasks.kt, Budgets in global/logik/Xp.kt.
 */
package de.oscar.tagesplan.quests.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.LONG_WEEKLY_BUDGET
import de.oscar.tagesplan.global.logik.QuestState
import de.oscar.tagesplan.global.logik.TaskPlan
import de.oscar.tagesplan.global.logik.TaskRules.longQuest
import de.oscar.tagesplan.global.logik.TaskRules.periodOn
import de.oscar.tagesplan.global.logik.TaskRules.progressKey
import de.oscar.tagesplan.global.logik.XpKind
import de.oscar.tagesplan.global.logik.XpRules.budgetLeft
import de.oscar.tagesplan.global.ui.SectionHeader
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDate

/**
 * Längere Aufgaben mit laufendem Zeitraum: Fortschritt, Restzeit und Wochenbudget. Antippen ist ein Schritt, „−“
 * nimmt einen zurück; die Münze fliegt erst beim letzten.
 *
 * @param todos Einträge der To-do-Liste
 * @param quests Punktestand mit Protokoll
 * @param today heutiges Datum
 * @param progress Fortschritt je Aufgabe und Zeitraum
 * @param onLongStep wird mit Aufgabe und +1/−1 aufgerufen
 */
internal fun LazyListScope.longTasks(
    todos: List<TodoItem>,
    quests: QuestState,
    today: LocalDate,
    progress: Map<String, Pair<Int, LocalDate>>,
    onLongStep: (TodoItem, Int) -> Unit,
) {
    val longs = todos.mapNotNull { t -> periodOn(t, today)?.let { t to it } }
    if (longs.isEmpty()) return
    item {
        val done = longs.count { (t, p) -> (progress[progressKey(t, p)]?.first ?: 0) >= (t.plan as TaskPlan.Span).target }
        SectionHeader("Längere Aufgaben", "$done/${longs.size}")
        BudgetLine("Wochenbudget, gezählt beim Abschluss", LONG_WEEKLY_BUDGET - budgetLeft(quests.awards, XpKind.Long, today), LONG_WEEKLY_BUDGET)
    }
    items(longs, key = { "long:" + it.first.id }) { (item, period) ->
        val quest = longQuest(item, period)
        val span = item.plan as TaskPlan.Span
        val steps = progress[progressKey(item, period)]?.first ?: 0
        val complete = steps >= span.target
        val amount = if (complete) quests.awards.lastOrNull { it.id == quest.id }?.base ?: 0 else quests.payable(quest, today)
        val left = period.daysLeft(today)
        val hint = listOfNotNull(
            item.level.label,
            if (span.week) "Woche" else "${span.days} Tage",
            "$steps/${span.target}".takeIf { span.target > 1 },
            "wiederholt".takeIf { span.repeat },
            if (left == 1) "letzter Tag" else "noch $left Tage",
            "Wochenbudget voll".takeIf { !complete && amount == 0 },
        ).joinToString(" · ")
        val undo: (@Composable () -> Unit)? = if (!complete && steps > 0) {
            { TextAction("  −  ", Ink.Secondary) { onLongStep(item, -1) }; Spacer(Modifier.width(10.dp)) }
        } else null
        QuestRow(
            quest.copy(hint = hint),
            done = complete,
            onToggle = { onLongStep(item, if (complete) -1 else 1) },
            amount = amount,
            coins = !complete && steps + 1 >= span.target,
            trailing = undo,
            modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = glideSpec()),
        )
    }
}

/**
 * Verbrauchtes Budget als dünner Balken mit Zahl.
 *
 * @param label Beschriftung
 * @param used verbrauchte XP
 * @param budget höchstens
 */
@Composable
internal fun BudgetLine(label: String, used: Int, budget: Int) {
    Spacer(Modifier.height(12.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.weight(1f))
        Box(Modifier.width(64.dp).height(2.dp).background(Ink.Track)) {
            Box(Modifier.fillMaxWidth((used.toFloat() / budget).coerceIn(0f, 1f)).height(2.dp).background(if (used >= budget) BlockColors.Yellow else Ink.Secondary))
        }
        Spacer(Modifier.width(12.dp))
        Text("$used/$budget XP", style = Type.Clock, color = Ink.Secondary)
    }
}

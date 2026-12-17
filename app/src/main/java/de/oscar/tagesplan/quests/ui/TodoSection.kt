/*
 * Eigene Aufgaben als Listenabschnitt im Quests-Tab: heute fällige Tagesaufgaben, darunter die längeren
 * (LongTasks.kt). Editor in TodoEditor.kt; die Mahlzeiten stehen unter Heute und in Optionen → Küche.
 */
package de.oscar.tagesplan.quests.ui

import de.oscar.tagesplan.global.logik.TaskRules.windowLabel
import de.oscar.tagesplan.global.logik.TaskRules.taskLabel
import java.time.LocalDate
import de.oscar.tagesplan.global.logik.TaskRules.isOver
import de.oscar.tagesplan.global.logik.TaskRules.isDueOn
import de.oscar.tagesplan.global.logik.XpRules.budgetLeft
import de.oscar.tagesplan.global.logik.XpKind
import de.oscar.tagesplan.global.logik.TaskPlan
import de.oscar.tagesplan.global.logik.QuestState
import de.oscar.tagesplan.global.logik.OWN_DAILY_BUDGET
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.oscar.tagesplan.global.daten.BreakfastId
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.TodoRules.moveTodo
import de.oscar.tagesplan.global.logik.TodoRules.newTodoId
import de.oscar.tagesplan.global.logik.TodoRules.todoQuest
import de.oscar.tagesplan.global.logik.TodoSort
import de.oscar.tagesplan.global.ui.SectionHeader
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.quests.logik.QuestSorting.sortTodos

/**
 * Zustand der To-do-Liste (Bearbeiten, Ziehen, Sortierung); lebt in [KronosApp], damit er Tab-Wechsel übersteht.
 *
 * @param sort gewählte Sortierung
 */
internal class TodoUi(sort: TodoSort) {
    /** Gewählte Sortierung */
    var sort by mutableStateOf(sort)
    /** true = Bearbeiten-Modus */
    var editing by mutableStateOf(false)
    /** Aufgabe im Editor; null = keine */
    var edited by mutableStateOf<TodoItem?>(null)
    /** Reihenfolge während des Ziehens; null = gespeicherte */
    var draft by mutableStateOf<List<TodoItem>?>(null)
    /** Gezogene Aufgabe */
    var dragId by mutableStateOf<String?>(null)
    var dragDy by mutableFloatStateOf(0f)
}

/**
 * Eigene Aufgaben als Abschnitt einer LazyColumn: die heute fälligen mit dem Tagesbudget, darunter die längeren.
 * Beim Bearbeiten alle Aufgaben in eigener Reihenfolge. Griff nur in eigener Reihenfolge und beim Bearbeiten.
 * [onTodosChange] bekommt die ganze geänderte Liste.
 *
 * @param ui Zustand der Eingabe
 * @param todos Einträge der To-do-Liste
 * @param quests Punktestand, XP und erledigte Quests
 * @param today heutiges Datum
 * @param progress Fortschritt längerer Aufgaben
 * @param onLongStep wird mit Aufgabe und +1/−1 aufgerufen
 * @param settledDone Erledigt-Stand für die Sortierung (nach der Animation)
 * @param onToggleTodo wird beim Abhaken eines To-dos aufgerufen
 * @param onTodosChange wird mit der geänderten To-do-Liste aufgerufen
 * @param onSort wird mit der neuen Sortierung aufgerufen
 */
internal fun LazyListScope.todoSection(
    ui: TodoUi,
    todos: List<TodoItem>,
    quests: QuestState,
    today: LocalDate,
    settledDone: Set<String>,
    progress: Map<String, Pair<Int, LocalDate>>,
    onLongStep: (TodoItem, Int) -> Unit,
    onToggleTodo: (TodoItem) -> Unit,
    onTodosChange: (List<TodoItem>) -> Unit,
    onSort: (TodoSort) -> Unit,
) {
    val doneToday = quests.doneOn(today)
    val own = ui.editing || ui.draft != null
    val others = todos.filter { !it.isMeal }
    // Heute fällig; längere Aufgaben nie (die haben ihren eigenen Abschnitt).
    val due = others.filter { isDueOn(it, today) }
    val shown = if (ui.editing) (ui.draft ?: todos).filter { !it.isMeal }
    else (ui.draft ?: sortTodos(todos, ui.sort) { todoQuest(it).id in settledDone }).filter { t -> due.any { it.id == t.id } }
    val draggable = own || ui.sort == TodoSort.Own
    item {
        SectionHeader(
            "Eigene Aufgaben",
            if (ui.editing) "${others.size}" else "heute ${due.count { todoQuest(it).id in doneToday }}/${due.size}",
            action = if (ui.editing) "FERTIG" else "BEARBEITEN",
        ) { ui.editing = !ui.editing; ui.edited = null }
        if (!ui.editing) {
            BudgetLine("Tagesbudget, Blöcke zählen mit", OWN_DAILY_BUDGET - budgetLeft(quests.awards, XpKind.Own, today), OWN_DAILY_BUDGET)
            if (due.size > 1) SortChips(TodoSort.entries, ui.sort, { it.label }, onSelect = onSort)
        }
    }
    items(shown, key = { "todo:" + it.id }) { item ->
        val haptic = LocalHapticFeedback.current
        val dragging = ui.dragId == item.id
        var rowHeight by remember { mutableIntStateOf(0) }
        val gripContent: @Composable () -> Unit = {
            DragGrip(
                onStart = { ui.dragId = item.id; ui.draft = todos; ui.dragDy = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                onDrag = { dy ->
                    val list = ui.draft
                    if (list != null) {
                        ui.dragDy += dy
                        val i = list.indexOfFirst { it.id == ui.dragId }
                        val half = rowHeight / 2f
                        // Über die halbe Zeilenhöhe hinaus: Platz mit dem Nachbarn tauschen, Versatz zurückrechnen.
                        if (ui.dragDy > half && i < list.lastIndex) { ui.draft = moveTodo(list, i, i + 1); ui.dragDy -= rowHeight; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        else if (ui.dragDy < -half && i > 0) { ui.draft = moveTodo(list, i, i - 1); ui.dragDy += rowHeight; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                    }
                },
                onEnd = {
                    ui.draft?.takeIf { it != todos }?.let(onTodosChange)
                    ui.draft = null; ui.dragId = null; ui.dragDy = 0f
                },
            )
        }
        val grip = gripContent.takeIf { draggable }
        Box(
            Modifier
                .animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = if (dragging || ui.draft != null) null else glideSpec())
                .zIndex(if (dragging) 1f else 0f)
                .onSizeChanged { rowHeight = it.height }
                .graphicsLayer { translationY = if (dragging) ui.dragDy else 0f }
                .background(if (dragging) Ink.Surface else Color.Transparent),
        ) {
            when {
                ui.edited?.id == item.id -> TodoEditor(
                    initial = item,
                    canDelete = item.id != BreakfastId,
                    today = today,
                    onSave = { changed -> onTodosChange(todos.map { if (it.id == changed.id) changed else it }); ui.edited = null },
                    onDelete = { onTodosChange(todos.filter { it.id != item.id }); ui.edited = null },
                    onCancel = { ui.edited = null },
                )
                ui.editing -> TodoEditRow(item, today, grip ?: {}) { ui.edited = item }
                else -> {
                    val quest = todoQuest(item)
                    val done = quest.id in doneToday
                    val amount = if (done) quests.paid(quest.id, today) ?: quest.refund else quests.payable(quest, today)
                    QuestRow(quest.copy(hint = todoHint(item, amount, done)), done = done, onToggle = { onToggleTodo(item) }, grip = grip, amount = amount)
                }
            }
        }
    }
    if (ui.editing) item {
        val edited = ui.edited
        if (edited != null && todos.none { it.id == edited.id }) {
            TodoEditor(edited, canDelete = false, today = today, onSave = { onTodosChange(todos + it); ui.edited = null }, onDelete = {}, onCancel = { ui.edited = null })
        } else {
            Spacer(Modifier.height(14.dp))
            TextAction("+ Aufgabe hinzufügen", BlockColors.Green) { ui.edited = TodoItem(newTodoId(todos), "", null, 0) }
        }
    }
    if (!ui.editing) longTasks(todos, quests, today, progress, onLongStep)
}

/**
 * Hinweistext unter einer Aufgabe.
 *
 * @param item Aufgabe
 * @param amount XP, die sie bringt bzw. brachte
 * @param done true = heute erledigt
 * @return Uhrzeit, Stufe, Zeitplan und Budget-Hinweis
 */
private fun todoHint(item: TodoItem, amount: Int, done: Boolean): String = listOfNotNull(
    item.time?.let(::formatClock),
    item.level.label,
    taskLabel(item).takeIf { item.plan != TaskPlan.Daily || windowLabel(item) != null },
    when {
        done -> null
        amount == 0 -> "Tagesbudget voll"
        amount < item.level.xp -> "Rest vom Tagesbudget"
        else -> null
    },
).joinToString(" · ")

/**
 * Zeile im Bearbeiten-Modus: Uhrzeit, Name, Stufe und Zeitplan, Pfeil. Antippen öffnet den Editor.
 *
 * @param item Aufgabe
 * @param today heutiges Datum (abgelaufene sind blass)
 * @param grip Ziehgriff links
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
private fun TodoEditRow(item: TodoItem, today: LocalDate, grip: @Composable () -> Unit, onClick: () -> Unit) {
    val over = isOver(item, today)
    Column(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            grip()
            Text(item.time?.let(::formatClock) ?: "--:--", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(52.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = Type.RowTitle, color = if (over) Ink.Tertiary else Ink.Primary)
                Text(listOfNotNull(item.level.label, taskLabel(item), "vorbei".takeIf { over }).joinToString(" · "), style = Type.RowHint, color = Ink.Tertiary)
            }
            Text("›", style = Type.RowTitle, color = Ink.Tertiary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/*
 * To-do-Liste als Listenabschnitt.
 */
package de.oscar.tagesplan.quests.ui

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
import de.oscar.tagesplan.global.logik.Meal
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
    var sort by mutableStateOf(sort)
    var editing by mutableStateOf(false)
    var edited by mutableStateOf<TodoItem?>(null)
    var draft by mutableStateOf<List<TodoItem>?>(null)
    var dragId by mutableStateOf<String?>(null)
    var dragDy by mutableFloatStateOf(0f)
}

/**
 * Tägliche To-do-Liste (Mahlzeiten und mehr) als Abschnitt einer LazyColumn. Griff nur in eigener Reihenfolge
 * und beim Bearbeiten (dann immer eigene Reihenfolge). [onTodosChange] bekommt die ganze geänderte Liste.
 *
 * @param ui Zustand der Eingabe
 * @param todos Einträge der To-do-Liste
 * @param doneToday IDs der heute erledigten Quests
 * @param settledDone Erledigt-Stand für die Sortierung (nach der Animation)
 * @param onToggleTodo wird beim Abhaken eines To-dos aufgerufen
 * @param onTodosChange wird mit der geänderten To-do-Liste aufgerufen
 * @param onSort wird mit der neuen Sortierung aufgerufen
 */
internal fun LazyListScope.todoSection(
    ui: TodoUi,
    todos: List<TodoItem>,
    doneToday: Set<String>,
    settledDone: Set<String>,
    onToggleTodo: (TodoItem) -> Unit,
    onTodosChange: (List<TodoItem>) -> Unit,
    onSort: (TodoSort) -> Unit,
) {
    val own = ui.editing || ui.draft != null
    // Die Mahlzeiten werden seit 1.36.0 unter Heute und auf der Karte abgehakt; Name, Zeit und Punkte stehen in Optionen → Küche.
    val mealIds = Meal.entries.map { it.todoId }
    val others = todos.filter { it.id !in mealIds }
    val shown = (if (own) ui.draft ?: todos else sortTodos(todos, ui.sort) { todoQuest(it).id in settledDone }).filter { it.id !in mealIds }
    val draggable = own || ui.sort == TodoSort.Own
    item {
        SectionHeader(
            "To-do · täglich",
            "heute ${others.count { todoQuest(it).id in doneToday }}/${others.size}",
            action = if (ui.editing) "FERTIG" else "BEARBEITEN",
        ) { ui.editing = !ui.editing; ui.edited = null }
        if (!ui.editing) SortChips(TodoSort.entries, ui.sort, { it.label }, onSelect = onSort)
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
                    onSave = { changed -> onTodosChange(todos.map { if (it.id == changed.id) changed else it }); ui.edited = null },
                    onDelete = { onTodosChange(todos.filter { it.id != item.id }); ui.edited = null },
                    onCancel = { ui.edited = null },
                )
                ui.editing -> TodoEditRow(item, grip ?: {}) { ui.edited = item }
                else -> QuestRow(todoQuest(item).copy(hint = todoHint(item)), done = todoQuest(item).id in doneToday, onToggle = { onToggleTodo(item) }, grip = grip)
            }
        }
    }
    if (ui.editing) item {
        val edited = ui.edited
        if (edited != null && todos.none { it.id == edited.id }) {
            TodoEditor(edited, canDelete = false, onSave = { onTodosChange(todos + it); ui.edited = null }, onDelete = {}, onCancel = { ui.edited = null })
        } else {
            Spacer(Modifier.height(14.dp))
            TextAction("+ Eintrag hinzufügen", BlockColors.Green) { ui.edited = TodoItem(newTodoId(todos), "", null, 0) }
        }
    }
}

/**
 * Hinweistext unter einem To-do.
 *
 * @param item Eintrag der To-do-Liste
 * @return Text oder null
 */
private fun todoHint(item: TodoItem): String? =
    listOfNotNull(item.time?.let(::formatClock), "beendet den Wecker".takeIf { item.id == BreakfastId }).joinToString(" · ").ifEmpty { null }

/**
 * Zeile im Bearbeiten-Modus: Uhrzeit, Name, Punkte, Pfeil. Antippen öffnet den Editor.
 *
 * @param item Eintrag der To-do-Liste
 * @param grip Ziehgriff links, null = keiner
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
private fun TodoEditRow(item: TodoItem, grip: @Composable () -> Unit, onClick: () -> Unit) {
    Column(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            grip()
            Text(item.time?.let(::formatClock) ?: "--:--", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(52.dp))
            Spacer(Modifier.width(14.dp))
            Text(item.name, style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
            Text("+${item.points} P  ", style = Type.Clock, color = Ink.Tertiary)
            Text("›", style = Type.RowTitle, color = Ink.Tertiary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.BreakfastId
import de.oscar.tagesplan.data.DefaultTodos
import de.oscar.tagesplan.data.ExtraQuests
import de.oscar.tagesplan.data.MAX_TODO_POINTS
import de.oscar.tagesplan.data.TodoItem
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.newTodoId
import de.oscar.tagesplan.logic.parseClock
import de.oscar.tagesplan.logic.todoQuest
import androidx.compose.foundation.clickable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.zIndex
import de.oscar.tagesplan.logic.moveTodo
import de.oscar.tagesplan.data.Quest
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type

/**
 * Quests: Punktestand, Morgen-Wertung des Weckers, tägliche To-do-Liste (bearbeitbar) und freiwillige Extra-Quests.
 * [onTodosChange] bekommt die ganze geänderte Liste.
 */
@Composable
fun QuestsScreen(
    points: Int,
    doneToday: Set<String>,
    onToggle: (Quest) -> Unit,
    todos: List<TodoItem> = DefaultTodos,
    onToggleTodo: (TodoItem) -> Unit = {},
    onTodosChange: (List<TodoItem>) -> Unit = {},
    morningSummary: String? = null,
) {
    var editing by remember { mutableStateOf(false) }
    var edited by remember { mutableStateOf<TodoItem?>(null) }
    // Ziehen am Griff: Vorschau-Reihenfolge und Versatz des gezogenen Eintrags; gespeichert wird beim Loslassen.
    var draft by remember { mutableStateOf<List<TodoItem>?>(null) }
    var dragId by remember { mutableStateOf<String?>(null) }
    var dragDy by remember { mutableFloatStateOf(0f) }
    val haptic = LocalHapticFeedback.current
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 32.dp)) {
        item {
            PointsHeader(points, "Kein Muss. Nur Bonus.")
            morningSummary?.let {
                Spacer(Modifier.height(28.dp))
                Label("Heute Morgen")
                Spacer(Modifier.height(8.dp))
                it.lines().forEach { line -> Text(line, style = Type.RowHint, color = Ink.Secondary) }
            }
            Spacer(Modifier.height(40.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Label("To-do · täglich")
                Spacer(Modifier.weight(1f))
                Label("heute ${todos.count { todoQuest(it).id in doneToday }}/${todos.size}")
                Spacer(Modifier.width(18.dp))
                Text(
                    if (editing) "FERTIG" else "BEARBEITEN",
                    style = Type.Label,
                    color = Ink.Secondary,
                    modifier = Modifier.clickable(role = Role.Button) { editing = !editing; edited = null }.padding(vertical = 8.dp),
                )
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        }
        items(draft ?: todos, key = { "todo:" + it.id }) { item ->
            val dragging = dragId == item.id
            var rowHeight by remember { mutableIntStateOf(0) }
            val grip = @Composable {
                DragGrip(
                    onStart = { dragId = item.id; draft = todos; dragDy = 0f; haptic.performHapticFeedback(HapticFeedbackType.LongPress) },
                    onDrag = { dy ->
                        val list = draft
                        if (list != null) {
                            dragDy += dy
                            val i = list.indexOfFirst { it.id == dragId }
                            val half = rowHeight / 2f
                            // Über die halbe Zeilenhöhe hinaus: Platz mit dem Nachbarn tauschen, Versatz zurückrechnen.
                            if (dragDy > half && i < list.lastIndex) { draft = moveTodo(list, i, i + 1); dragDy -= rowHeight; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                            else if (dragDy < -half && i > 0) { draft = moveTodo(list, i, i - 1); dragDy += rowHeight; haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }
                        }
                    },
                    onEnd = {
                        draft?.takeIf { it != todos }?.let(onTodosChange)
                        draft = null; dragId = null; dragDy = 0f
                    },
                )
            }
            Box(
                Modifier
                    .zIndex(if (dragging) 1f else 0f)
                    .onSizeChanged { rowHeight = it.height }
                    .graphicsLayer { translationY = if (dragging) dragDy else 0f }
                    .background(if (dragging) Ink.Surface else Color.Transparent),
            ) {
                when {
                    edited?.id == item.id -> TodoEditor(
                        initial = item,
                        canDelete = item.id != BreakfastId,
                        onSave = { changed -> onTodosChange(todos.map { if (it.id == changed.id) changed else it }); edited = null },
                        onDelete = { onTodosChange(todos.filter { it.id != item.id }); edited = null },
                        onCancel = { edited = null },
                    )
                    editing -> TodoEditRow(item, grip) { edited = item }
                    else -> QuestRow(todoQuest(item).copy(hint = todoHint(item)), done = todoQuest(item).id in doneToday, onToggle = { onToggleTodo(item) }, grip = grip)
                }
            }
        }
        if (editing) item {
            val isNew = edited != null && todos.none { it.id == edited!!.id }
            if (isNew) {
                TodoEditor(edited!!, canDelete = false, onSave = { onTodosChange(todos + it); edited = null }, onDelete = {}, onCancel = { edited = null })
            } else {
                Spacer(Modifier.height(14.dp))
                TextAction("+ Eintrag hinzufügen", BlockColors.Green) { edited = TodoItem(newTodoId(todos), "", null, 0) }
            }
        }
        item {
            Spacer(Modifier.height(40.dp))
            Row {
                Label("Extra-Quests")
                Spacer(Modifier.weight(1f))
                Label("heute ${ExtraQuests.count { it.id in doneToday }}/${ExtraQuests.size}")
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        }
        items(ExtraQuests, key = { it.id }) { quest ->
            QuestRow(quest, done = quest.id in doneToday, onToggle = { onToggle(quest) })
        }
    }
}

/** Punktestand groß in Mono, darunter ein kurzer Satz. Auch im Shop. */
@Composable
internal fun PointsHeader(points: Int, note: String) {
    Label("Punkte")
    Spacer(Modifier.height(8.dp))
    Text(
        buildAnnotatedString {
            append("$points")
            withStyle(Type.Unit.toSpanStyle().copy(color = Ink.Secondary)) { append(" P") }
        },
        style = Type.Countdown,
        color = Ink.Primary,
    )
    Spacer(Modifier.height(4.dp))
    Text(note, style = Type.Hint, color = Ink.Tertiary)
}

@Composable
private fun QuestRow(quest: Quest, done: Boolean, onToggle: () -> Unit, grip: (@Composable () -> Unit)? = null) {
    Column(Modifier.toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() })) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            grip?.invoke()
            val box = Modifier.size(18.dp)
            val shape = RoundedCornerShape(3.dp)
            Box(
                if (done) box.background(BlockColors.Green, shape) else box.border(1.5.dp, Ink.Tertiary, shape),
            )
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    quest.title,
                    style = Type.RowTitle.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                    color = if (done) Ink.Tertiary else Ink.Primary,
                )
                quest.hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
            }
            Text("+${quest.points}", style = Type.Clock, color = if (done) Ink.Tertiary else Ink.Secondary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/**
 * Griff (drei Striche) zum Verschieben: sofort senkrecht ziehen, ohne langes Drücken.
 * Schluckt Antippen, damit ein Tipp auf den Griff nichts abhakt.
 */
@Composable
private fun DragGrip(onStart: () -> Unit, onDrag: (Float) -> Unit, onEnd: () -> Unit) {
    val start by rememberUpdatedState(onStart)
    val drag by rememberUpdatedState(onDrag)
    val end by rememberUpdatedState(onEnd)
    Box(
        Modifier
            .size(width = 40.dp, height = 44.dp)
            .semantics { contentDescription = "Verschieben" }
            .pointerInput(Unit) { detectTapGestures { } }
            .pointerInput(Unit) {
                detectVerticalDragGestures(
                    onDragStart = { start() },
                    onVerticalDrag = { change, dy -> change.consume(); drag(dy) },
                    onDragEnd = { end() },
                    onDragCancel = { end() },
                )
            },
        contentAlignment = Alignment.CenterStart,
    ) {
        GripLines(Ink.Tertiary)
    }
}

private fun todoHint(item: TodoItem): String? =
    listOfNotNull(item.time?.let(::formatClock), "beendet den Wecker".takeIf { item.id == BreakfastId }).joinToString(" · ").ifEmpty { null }

/** Zeile im Bearbeiten-Modus: Uhrzeit, Name, Punkte, Pfeil. Antippen öffnet den Editor. */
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

/** Editor für einen Eintrag: Name, Uhrzeit (optional), Punkte 0–10, Löschen (nicht bei Frühstück, das braucht der Wecker). */
@Composable
private fun TodoEditor(initial: TodoItem, canDelete: Boolean, onSave: (TodoItem) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
    var name by remember { mutableStateOf(initial.name) }
    var time by remember { mutableStateOf(initial.time?.let(::formatClock).orEmpty()) }
    var points by remember { mutableStateOf(initial.points.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    Column(
        Modifier
            .padding(vertical = 12.dp)
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, Ink.Hairline, RoundedCornerShape(4.dp))
            .padding(18.dp),
    ) {
        Field("Name", name, { name = it })
        Field("Uhrzeit (optional)", time, { time = it }, KeyboardType.Number, mono = true)
        Field("Punkte (0–$MAX_TODO_POINTS)", points, { points = it.filter(Char::isDigit).take(2) }, KeyboardType.Number, mono = true)
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = Type.RowHint, color = BlockColors.Red)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val parsedTime = if (time.isBlank()) null else parseClock(time)
                val p = points.toIntOrNull() ?: 0
                error = when {
                    name.isBlank() -> "Bitte einen Namen eingeben."
                    time.isNotBlank() && parsedTime == null -> "Uhrzeit als HH:MM eingeben oder leer lassen."
                    p > MAX_TODO_POINTS -> "Höchstens $MAX_TODO_POINTS Punkte."
                    else -> null
                }
                if (error == null) onSave(initial.copy(name = name.trim(), time = parsedTime, points = p))
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary, onCancel)
            if (canDelete) {
                Spacer(Modifier.weight(1f))
                TextAction("Löschen", BlockColors.Red, onDelete)
            }
        }
    }
}

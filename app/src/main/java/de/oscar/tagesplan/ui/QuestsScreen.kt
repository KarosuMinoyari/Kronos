package de.oscar.tagesplan.ui

import de.oscar.tagesplan.logic.Meal
import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.ui.unit.IntOffset
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Arrangement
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
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import de.oscar.tagesplan.data.BreakfastId
import de.oscar.tagesplan.data.ExtraQuests
import de.oscar.tagesplan.data.MAX_TODO_POINTS
import de.oscar.tagesplan.data.Quest
import de.oscar.tagesplan.data.TodoItem
import de.oscar.tagesplan.logic.FX_ROW_MS
import de.oscar.tagesplan.logic.FX_TAP_LOCK_MS
import de.oscar.tagesplan.logic.FX_REVERSE_MS
import de.oscar.tagesplan.logic.easeInOut
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.drawscope.Stroke
import de.oscar.tagesplan.logic.QuestSort
import de.oscar.tagesplan.logic.TapGate
import de.oscar.tagesplan.logic.TodoSort
import de.oscar.tagesplan.logic.barAlpha
import de.oscar.tagesplan.logic.barProgress
import de.oscar.tagesplan.logic.barTipInRow
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.layout.findRootCoordinates
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.moveTodo
import de.oscar.tagesplan.logic.newTodoId
import de.oscar.tagesplan.logic.parseClock
import de.oscar.tagesplan.logic.sortQuests
import de.oscar.tagesplan.logic.sortTodos
import de.oscar.tagesplan.logic.todoQuest
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.data.RatedDay
import de.oscar.tagesplan.logic.Grade
import de.oscar.tagesplan.logic.RATING_BLOCKS_MAX
import de.oscar.tagesplan.logic.RATING_QUEST_BONUS_MAX
import de.oscar.tagesplan.logic.RATING_RHYTHM_MAX
import de.oscar.tagesplan.logic.STREAK_THRESHOLD
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Quests: Morgen-Wertung des Weckers und freiwillige Extra-Quests (sortierbar). Das Guthaben steht oben in der Kopfzeile.
 * Die tägliche To-do-Liste liegt seit 1.15.0 in der Küche ([todoSection]).
 */
@Composable
fun QuestsScreen(
    doneToday: Set<String>,
    settledDone: Set<String>,
    onToggle: (Quest) -> Unit,
    sort: QuestSort,
    onSort: (QuestSort) -> Unit,
    morningSummary: String? = null,
    rating: RatedDay? = null,
    streak: Int = 0,
    ratings: Map<LocalDate, Int> = emptyMap(),
    today: LocalDate = LocalDate.now(),
    todos: LazyListScope.() -> Unit = {},
) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 32.dp)) {
        item {
            Text("Kein Muss. Nur Bonus.", style = Type.Hint, color = Ink.Tertiary)
            rating?.let { DayRatingCard(it, streak) }
            StreakOverview(ratings, today)
            morningSummary?.let {
                Spacer(Modifier.height(28.dp))
                Label("Heute Morgen")
                Spacer(Modifier.height(8.dp))
                it.lines().forEach { line -> Text(line, style = Type.RowHint, color = Ink.Secondary) }
            }
            SectionHeader("Extra-Quests", "heute ${ExtraQuests.count { it.id in doneToday }}/${ExtraQuests.size}")
            SortChips(QuestSort.entries, sort, { it.label }, onSelect = onSort)
        }
        // Sortiert nach dem „gesetzten“ Stand: eine gerade abgehakte Quest springt erst nach ihrer Animation.
        items(sortQuests(ExtraQuests, sort, settledDone), key = { it.id }) { quest ->
            QuestRow(quest, done = quest.id in doneToday, onToggle = { onToggle(quest) }, modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = glideSpec()))
        }
        todos()
    }
}

private val RATING_DATE = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/** Tages-Rating des zuletzt bewerteten Tages: Note und Zahl groß, darunter die drei Teile und die Streak. */
@Composable
private fun DayRatingCard(rated: RatedDay, streak: Int) {
    val r = rated.rating
    val color = when (r.grade) {
        Grade.S -> BlockColors.Yellow
        Grade.A -> BlockColors.Green
        Grade.B -> BlockColors.Cyan
        Grade.C -> Ink.Secondary
    }
    Spacer(Modifier.height(28.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(if (rated.day == LocalDate.now().minusDays(1)) "Gestern" else rated.day.format(RATING_DATE))
        Spacer(Modifier.weight(1f))
        Label(if (r.passed) "Geschafft" else "Unter $STREAK_THRESHOLD", color = if (r.passed) BlockColors.Green else Ink.Tertiary)
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        Text(r.grade.name, style = Type.Countdown, color = color)
        Spacer(Modifier.width(16.dp))
        Text("${r.total}", style = Type.Countdown.copy(fontSize = Type.NextTitle.fontSize), color = Ink.Primary, modifier = Modifier.padding(bottom = 6.dp))
        Text(" / 100", style = Type.Clock, color = Ink.Tertiary, modifier = Modifier.padding(bottom = 9.dp))
    }
    Spacer(Modifier.height(10.dp))
    RatingPart("Rhythmus" + if (r.rhythmMeasured) "" else " (geschätzt, Wecker aus)", r.rhythm, RATING_RHYTHM_MAX)
    RatingPart("Zeitblöcke", r.blocks, RATING_BLOCKS_MAX)
    RatingPart("Quest-Bonus", r.bonus, RATING_QUEST_BONUS_MAX, prefix = "+")
    Spacer(Modifier.height(8.dp))
    Text(
        if (streak > 0) "Streak: $streak ${if (streak == 1) "Tag" else "Tage"} ab $STREAK_THRESHOLD Punkten" else "Streak: noch keine. Ab $STREAK_THRESHOLD Punkten zählt ein Tag.",
        style = Type.RowHint, color = Ink.Secondary,
    )
}

@Composable
internal fun RatingPart(label: String, value: Int, max: Int, prefix: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.weight(1f))
        Box(Modifier.width(72.dp).height(2.dp).background(Ink.Track)) {
            Box(Modifier.fillMaxWidth(value.toFloat() / max).height(2.dp).background(Ink.Secondary))
        }
        Spacer(Modifier.width(12.dp))
        Text("$prefix$value/$max", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(64.dp))
    }
}

/**
 * Erledigt-Stand, der Änderungen erst nach der Abhak-Animation übernimmt. Zum Sortieren, damit Zeilen nicht
 * unter dem Finger wegspringen.
 */
@Composable
internal fun rememberSettled(done: Set<String>, motion: Boolean): Set<String> =
    produceState(done, done, motion) {
        if (motion) delay(FX_ROW_MS)
        value = done
    }.value

/** Überschrift eines Bereichs mit Wert rechts und Haarlinie; [action] optional (z. B. „Bearbeiten“). */
@Composable
internal fun SectionHeader(title: String, right: String, action: String? = null, onAction: () -> Unit = {}) {
    Spacer(Modifier.height(40.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(title)
        Spacer(Modifier.weight(1f))
        Label(right)
        if (action != null) {
            Spacer(Modifier.width(18.dp))
            Text(action, style = Type.Label, color = Ink.Secondary, modifier = Modifier.clickable(role = Role.Button, onClick = onAction).padding(vertical = 8.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

/** Sortier-Auswahl: kleine Beschriftungen nebeneinander, die gewählte hell mit Strich darunter. */
@Composable
internal fun <T> SortChips(options: List<T>, selected: T, label: (T) -> String, title: String = "Sortierung", onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        Label(title, color = Ink.Tertiary)
        options.forEach { o ->
            val on = o == selected
            Column(Modifier.heightIn(min = 40.dp).selectable(on, role = Role.RadioButton) { onSelect(o) }, verticalArrangement = Arrangement.Center) {
                Label(label(o), color = if (on) Ink.Primary else Ink.Secondary)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(18.dp).height(2.dp).background(if (on) Ink.Primary else Color.Transparent))
            }
        }
    }
}

/** Zustand der To-do-Liste (Bearbeiten, Ziehen, Sortierung); lebt in [KronosApp], damit er Tab-Wechsel übersteht. */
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

private val BarColors = listOf(Color(0xFF9CF5D2), BlockColors.Green, Color(0xFF0E7A57)) // hell, mittel, dunkel

/**
 * Quest-Zeile. Abhaken: sofort gutschreiben, dann (mit Bewegung) drei grüne Pfeil-Balken mit Ease-in über die Zeile;
 * der erste macht aus der Punktezahl eine Münze, die zum Guthaben fliegt. Ein Antippen zählt nur einmal ([TapGate]).
 */
@Composable
private fun QuestRow(quest: Quest, done: Boolean, onToggle: () -> Unit, grip: (@Composable () -> Unit)? = null, modifier: Modifier = Modifier) {
    val fx = LocalCoinFx.current
    val scope = rememberCoroutineScope()
    val gate = remember { TapGate() }
    var startedAt by remember { mutableStateOf<Long?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    var coinGone by remember { mutableStateOf(false) }
    var reserved by remember { mutableIntStateOf(0) }
    var reverse by remember { mutableStateOf<Float?>(null) }
    val at = remember { arrayOfNulls<LayoutCoordinates>(2) } // Zeile, Punktezahl
    // Abstand der Zeile zum linken Bildschirmrand und Bildschirmbreite (px): die Balken laufen von Rand zu Rand.
    var edge by remember { mutableStateOf(0f to 0f) }

    LaunchedEffect(startedAt) {
        val t0 = startedAt ?: return@LaunchedEffect
        try {
            ticker(fx?.fps ?: 30) { now ->
                elapsed = now - t0
                val row = at[0]
                val points = at[1]
                if (!coinGone && row != null && points != null && row.isAttached && points.isAttached) {
                    val (rowLeft, screenWidth) = if (edge.second > 0f) edge else 0f to row.size.width.toFloat()
                    val tip = barTipInRow(barProgress(0, elapsed), rowLeft, screenWidth, row.size.height * 0.35f)
                    if (tip >= row.localPositionOf(points, Offset.Zero).x) {
                        coinGone = true
                        fx?.fly(reserved, points, Offset(points.size.width / 2f, points.size.height / 2f))
                        reserved = 0
                    }
                }
                elapsed < FX_ROW_MS
            }
        } finally {
            // Auch wenn die Zeile mitten in der Animation verschwindet: zurückgehaltene Punkte sofort zeigen.
            if (reserved > 0) fx?.release(reserved)
            reserved = 0
            startedAt = null
            coinGone = false
            gate.close(quest.id)
        }
    }

    val tap = {
        if (gate.tryOpen(quest.id)) {
            val crediting = !done
            onToggle()
            if (fx != null && fx.motion && crediting && quest.points > 0) {
                fx.reserve(quest.points)
                reserved = quest.points
                elapsed = 0
                startedAt = SystemClock.uptimeMillis()
            } else if (fx != null && fx.motion && !crediting) {
                // Abwählen: ruhiger Rückwärts-Übergang, dunkles Grün zieht sich nach links zurück. Keine Münzen.
                scope.launch {
                    try {
                        val t0 = SystemClock.uptimeMillis()
                        ticker(fx.fps) { now ->
                            val r = ((now - t0) / FX_REVERSE_MS.toFloat()).coerceAtMost(1f)
                            reverse = r
                            r < 1f
                        }
                    } finally {
                        reverse = null
                        gate.close(quest.id)
                    }
                }
            } else {
                scope.launch { delay(FX_TAP_LOCK_MS); gate.close(quest.id) }
            }
        }
    }
    val running = startedAt != null
    Column(
        modifier
            .toggleable(value = done, role = Role.Checkbox, onValueChange = { tap() })
            .onGloballyPositioned {
                at[0] = it
                edge = it.positionInRoot().x to it.findRootCoordinates().size.width.toFloat()
            }
            .drawWithContent {
                drawContent()
                reverse?.let { r ->
                    val e = easeInOut(r)
                    drawRect(BarColors[2], size = Size(size.width * (1f - e), size.height), alpha = 0.55f * (1f - e))
                }
                if (!running) return@drawWithContent
                val alpha = barAlpha(elapsed)
                val tip = size.height * 0.35f
                // Noch nicht gemessen: Zeile selbst als Bildschirm.
                val (rowLeft, screenWidth) = if (edge.second > 0f) edge else 0f to size.width
                val left = -rowLeft // linker Bildschirmrand in Koordinaten der Zeile
                BarColors.forEachIndexed { i, color ->
                    val p = barProgress(i, elapsed)
                    if (p <= 0f) return@forEachIndexed
                    val x = barTipInRow(p, rowLeft, screenWidth, tip)
                    val bar = Path().apply {
                        moveTo(left, 0f); lineTo(x - tip, 0f); lineTo(x, size.height / 2f); lineTo(x - tip, size.height); lineTo(left, size.height); close()
                    }
                    drawPath(bar, color, alpha = alpha)
                }
            },
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            grip?.invoke()
            val box = Modifier.size(18.dp)
            val shape = RoundedCornerShape(3.dp)
            // Erledigt: grünes Kästchen mit Haken, Zeile bleibt an ihrem Platz (abgedunkelt, durchgestrichen).
            Box(
                (if (done) box.background(BlockColors.Green, shape) else box.border(1.5.dp, Ink.Tertiary, shape)).drawWithContent {
                    if (done) {
                        val w = size.width
                        val check = Path().apply { moveTo(w * 0.22f, w * 0.52f); lineTo(w * 0.42f, w * 0.72f); lineTo(w * 0.78f, w * 0.30f) }
                        drawPath(check, Ink.Background, style = Stroke(width = w * 0.14f))
                    }
                },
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
            // Die Münze fliegt von hier los; die Zahl bleibt unsichtbar, bis die Balken weg sind.
            Text(
                "+${quest.points}",
                style = Type.Clock,
                color = if (done) Ink.Tertiary else Ink.Secondary,
                modifier = Modifier.onGloballyPositioned { at[1] = it }.graphicsLayer { alpha = if (coinGone) 0f else 1f },
            )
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
internal fun TodoEditor(initial: TodoItem, canDelete: Boolean, onSave: (TodoItem) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit) {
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

/** Sanftes Gleiten an den neuen Platz (Ease-in-out), nur mit „Bewegung“; sonst springt die Zeile. */
@Composable
private fun glideSpec(): FiniteAnimationSpec<IntOffset>? =
    if (LocalCoinFx.current?.motion == true) tween(durationMillis = 420, easing = FastOutSlowInEasing) else null

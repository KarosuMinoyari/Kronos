package de.oscar.tagesplan.ui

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
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.rememberScrollState
import de.oscar.tagesplan.data.DailyDay
import de.oscar.tagesplan.logic.SeasonResult
import de.oscar.tagesplan.logic.DAILY_ALL_BONUS
import de.oscar.tagesplan.logic.DAILY_BONUS_ID
import de.oscar.tagesplan.logic.LONG_WEEKLY_BUDGET
import de.oscar.tagesplan.logic.MAX_SPAN_DAYS
import de.oscar.tagesplan.logic.MAX_SPAN_TARGET
import de.oscar.tagesplan.logic.OWN_DAILY_BUDGET
import de.oscar.tagesplan.logic.QuestState
import de.oscar.tagesplan.logic.Rank
import de.oscar.tagesplan.logic.TaskLevel
import de.oscar.tagesplan.logic.TaskPlan
import de.oscar.tagesplan.logic.WEEKDAY_SHORT
import de.oscar.tagesplan.logic.XpKind
import de.oscar.tagesplan.logic.budgetLeft
import de.oscar.tagesplan.logic.catchUpLeft
import de.oscar.tagesplan.logic.formatTaskDate
import de.oscar.tagesplan.logic.isDueOn
import de.oscar.tagesplan.logic.isLong
import de.oscar.tagesplan.logic.isOver
import de.oscar.tagesplan.logic.levelFor
import de.oscar.tagesplan.logic.longQuest
import de.oscar.tagesplan.logic.parseTaskDate
import de.oscar.tagesplan.logic.periodOn
import de.oscar.tagesplan.logic.taskLabel
import de.oscar.tagesplan.logic.windowLabel
import de.oscar.tagesplan.logic.progressKey
import de.oscar.tagesplan.logic.seasonOf
import de.oscar.tagesplan.logic.seasonResult
import de.oscar.tagesplan.logic.seasonXp
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

/**
 * Quests: Saison (Rang, XP, Stufe, Rückenwind), Tages-Rating, Streak, Heute Morgen und die zufälligen Tagesquests
 * (sortierbar, einmal am Tag tauschen). Darunter eigene Aufgaben ([todoSection]). Das Guthaben steht oben in der Kopfzeile.
 */
@Composable
fun QuestsScreen(
    quests: QuestState,
    daily: DailyDay?,
    settledDone: Set<String>,
    onToggle: (Quest) -> Unit,
    onReroll: (Int) -> Unit,
    sort: QuestSort,
    onSort: (QuestSort) -> Unit,
    morningSummary: String? = null,
    rating: RatedDay? = null,
    streak: Int = 0,
    ratings: Map<LocalDate, Int> = emptyMap(),
    today: LocalDate = LocalDate.now(),
    seasons: List<SeasonResult> = emptyList(),
    seasonSeen: Int = Int.MAX_VALUE,
    onSeasonSeen: (Int) -> Unit = {},
    todos: LazyListScope.() -> Unit = {},
) {
    val doneToday = quests.doneOn(today)
    var swapping by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 32.dp)) {
        item {
            Text("Kein Muss. Nur Bonus.", style = Type.Hint, color = Ink.Tertiary)
            SeasonRecap(quests, today, seasons, seasonSeen, onSeasonSeen)
            SeasonCard(quests, today, seasons)
            rating?.let { DayRatingCard(it, streak) }
            StreakOverview(ratings, today)
            morningSummary?.let {
                Spacer(Modifier.height(28.dp))
                Label("Heute Morgen")
                Spacer(Modifier.height(8.dp))
                it.lines().forEach { line -> Text(line, style = Type.RowHint, color = Ink.Secondary) }
            }
            if (daily != null) {
                val open = daily.quests.any { it.id !in doneToday }
                SectionHeader(
                    "Tagesquests",
                    "heute ${daily.quests.count { it.id in doneToday }}/${daily.quests.size}",
                    action = when {
                        swapping -> "ABBRECHEN"
                        !daily.rerolled && open -> "TAUSCHEN"
                        else -> null
                    },
                ) { swapping = !swapping }
                if (swapping) {
                    Text("Eine offene Quest antippen: sie wird gegen eine andere derselben Stufe getauscht. Einmal am Tag.", style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 10.dp))
                } else {
                    SortChips(QuestSort.entries, sort, { it.label }, onSelect = onSort)
                }
            }
        }
        if (daily != null) {
            // Sortiert nach dem „gesetzten“ Stand: eine gerade abgehakte Quest springt erst nach ihrer Animation.
            items(sortQuests(daily.quests.map { it.quest }, sort, settledDone), key = { it.id }) { quest ->
                val dq = daily.quests.first { it.id == quest.id }
                val done = quest.id in doneToday
                val hint = listOfNotNull(dq.tier.label, dq.hint, "zählt automatisch".takeIf { dq.auto }).joinToString(" · ")
                val mod = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = glideSpec())
                if (swapping && !done) {
                    SwapRow(quest.copy(hint = hint), mod) {
                        onReroll(daily.quests.indexOfFirst { it.id == quest.id })
                        swapping = false
                    }
                } else {
                    QuestRow(
                        quest.copy(hint = hint),
                        done = done,
                        onToggle = { onToggle(quest) },
                        amount = if (done) quests.paid(quest.id, today) ?: quest.points else quest.points,
                        locked = dq.auto,
                        modifier = mod,
                    )
                }
            }
            item(key = DAILY_BONUS_ID) { BonusRow(done = DAILY_BONUS_ID in doneToday, amount = quests.paid(DAILY_BONUS_ID, today) ?: DAILY_ALL_BONUS) }
        }
        todos()
    }
}

private fun rankColor(rank: Rank): Color = when (rank) {
    Rank.Bronze -> BlockColors.Orange
    Rank.Silver -> Ink.Primary
    Rank.Gold -> BlockColors.Yellow
    Rank.Platinum -> BlockColors.Cyan
    Rank.Diamond -> BlockColors.Violet
}

/** Laufende Saison: Rang groß, Saison-XP, Fortschritt zum nächsten Rang, Stufe über alle Saisons, Rückenwind. */
@Composable
private fun SeasonCard(quests: QuestState, today: LocalDate, seasons: List<SeasonResult>) {
    val season = seasonOf(today)
    val xp = seasonXp(quests.awards, season)
    val rank = Rank.of(xp)
    val next = rank.next
    val level = levelFor(quests.xp)
    val wind = catchUpLeft(quests.awards, today)
    val left = season.daysLeft(today)
    Spacer(Modifier.height(28.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label("Saison ${season.number} · noch $left ${if (left == 1) "Tag" else "Tage"}")
        Spacer(Modifier.weight(1f))
        Label("Stufe ${level.level}", color = Ink.Secondary)
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        Text(rank.label, style = Type.NextTitle, color = rankColor(rank))
        Spacer(Modifier.width(14.dp))
        Text("$xp XP", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.padding(bottom = 3.dp))
    }
    Spacer(Modifier.height(10.dp))
    val share = next?.let { (xp - rank.minXp).toFloat() / (it.minXp - rank.minXp) } ?: 1f
    Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.Track)) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(2.dp).background(rankColor(rank)))
    }
    Spacer(Modifier.height(8.dp))
    Text(next?.let { "Noch ${it.minXp - xp} XP bis ${it.label}" } ?: "Höchster Rang dieser Saison", style = Type.RowHint, color = Ink.Secondary)
    Text("Stufe ${level.level}: ${level.into}/${level.need} XP bis Stufe ${level.level + 1}", style = Type.RowHint, color = Ink.Tertiary)
    if (wind > 0) {
        Text("Rückenwind: die nächsten $wind XP zählen doppelt (für verpasste Tage dieser Saison)", style = Type.RowHint, color = BlockColors.Yellow)
    }
    if (seasons.isNotEmpty()) {
        Text("Bisher: " + seasons.take(3).joinToString(" · ") { "S${it.number} ${it.rank.label}" }, style = Type.RowHint, color = Ink.Tertiary)
    }
}

/** Rückschau der letzten Saison, einmal nach ihrem Ende; „OK“ blendet sie aus. */
@Composable
private fun SeasonRecap(quests: QuestState, today: LocalDate, seasons: List<SeasonResult>, seen: Int, onSeen: (Int) -> Unit) {
    val current = seasonOf(today)
    if (seen >= current.number) return
    val previous = seasonOf(current.start.minusDays(1))
    val result = seasons.firstOrNull { it.number == previous.number } ?: seasonResult(quests.awards, previous)
    if (result.xp <= 0) return
    Spacer(Modifier.height(20.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, rankColor(result.rank).copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(18.dp),
    ) {
        Label("Saison ${result.number} vorbei")
        Spacer(Modifier.height(8.dp))
        Text(result.rank.label, style = Type.NextTitle, color = rankColor(result.rank))
        Spacer(Modifier.height(6.dp))
        Text("${result.xp} XP · beste Woche ${result.bestWeek} XP", style = Type.RowHint, color = Ink.Secondary)
        Text("Die neue Saison beginnt bei Bronze. Stufe und Punkte bleiben.", style = Type.RowHint, color = Ink.Tertiary)
        TextAction("OK", BlockColors.Green) { onSeen(current.number) }
    }
}

/** Zeile im Tausch-Modus: Antippen tauscht die Quest. */
@Composable
private fun SwapRow(quest: Quest, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("↻", style = Type.RowTitle, color = BlockColors.Cyan, modifier = Modifier.width(36.dp))
            Column(Modifier.weight(1f)) {
                Text(quest.title, style = Type.RowTitle, color = Ink.Primary)
                quest.hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
            }
            Label("TAUSCHEN", color = BlockColors.Cyan)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/** Bonus für alle Tagesquests: kommt von selbst, sobald alle erledigt sind. */
@Composable
private fun BonusRow(done: Boolean, amount: Int) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (done) "Alle Tagesquests erledigt" else "Bonus, wenn alle erledigt sind", style = Type.RowHint, color = if (done) BlockColors.Green else Ink.Tertiary, modifier = Modifier.weight(1f))
        Text("+$amount", style = Type.Clock, color = if (done) BlockColors.Green else Ink.Tertiary)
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
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (title.isNotEmpty()) Label(title, color = Ink.Tertiary)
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
 * Eigene Aufgaben als Abschnitt einer LazyColumn (seit 1.46.0; die Mahlzeiten stehen unter Heute und in Optionen → Küche):
 * die heute fälligen Tagesaufgaben mit dem Tagesbudget, darunter die längeren Aufgaben mit Fortschritt und Wochenbudget.
 * Beim Bearbeiten alle Aufgaben in eigener Reihenfolge. Griff nur in eigener Reihenfolge und beim Bearbeiten.
 * [onTodosChange] bekommt die ganze geänderte Liste, [onLongStep] einen Schritt (+1/−1) einer längeren Aufgabe.
 */
internal fun LazyListScope.todoSection(
    ui: TodoUi,
    todos: List<TodoItem>,
    quests: QuestState,
    today: LocalDate,
    settledDone: Set<String>,
    progress: Map<String, Pair<Int, LocalDate>>,
    onToggleTodo: (TodoItem) -> Unit,
    onLongStep: (TodoItem, Int) -> Unit,
    onTodosChange: (List<TodoItem>) -> Unit,
    onSort: (TodoSort) -> Unit,
) {
    val doneToday = quests.doneOn(today)
    val own = ui.editing || ui.draft != null
    val others = todos.filter { !it.isMeal }
    val due = others.filter { !it.isLong() && it.isDueOn(today) }
    val shown = if (ui.editing) (ui.draft ?: todos).filter { !it.isMeal }
    else (if (own) ui.draft ?: todos else sortTodos(todos, ui.sort) { todoQuest(it).id in settledDone }).filter { t -> due.any { it.id == t.id } }
    val draggable = own || ui.sort == TodoSort.Own
    val ownUsed = OWN_DAILY_BUDGET - budgetLeft(quests.awards, XpKind.Own, today)
    item {
        SectionHeader(
            "Eigene Aufgaben",
            if (ui.editing) "${others.size}" else "heute ${due.count { todoQuest(it).id in doneToday }}/${due.size}",
            action = if (ui.editing) "FERTIG" else "BEARBEITEN",
        ) { ui.editing = !ui.editing; ui.edited = null }
        if (!ui.editing) {
            BudgetLine("Tagesbudget, Blöcke unter Heute zählen mit", ownUsed, OWN_DAILY_BUDGET)
            if (due.size > 1) SortChips(TodoSort.entries, ui.sort, { it.label }, onSelect = onSort)
            if (due.isEmpty()) Text("Heute keine eigenen Aufgaben. „Bearbeiten“ legt welche an.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(top = 14.dp))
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
                    val amount = if (done) quests.paid(quest.id, today) ?: 0 else quests.payable(quest, today)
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
    // Längere Aufgaben: nur mit laufendem Zeitraum; beim Bearbeiten stehen sie oben in der Liste.
    val longs = if (ui.editing) emptyList() else others.mapNotNull { t -> t.periodOn(today)?.let { t to it } }
    if (longs.isNotEmpty()) {
        item {
            SectionHeader("Längere Aufgaben", "${longs.count { (t, p) -> (progress[progressKey(t, p)]?.first ?: 0) >= t.target }}/${longs.size}")
            BudgetLine("Wochenbudget, gezählt in der Woche des Abschlusses", LONG_WEEKLY_BUDGET - budgetLeft(quests.awards, XpKind.Long, today), LONG_WEEKLY_BUDGET)
        }
        items(longs, key = { "long:" + it.first.id }) { (item, period) ->
            val quest = longQuest(item, period)
            val steps = progress[progressKey(item, period)]?.first ?: 0
            val target = item.target
            val complete = steps >= target
            val amount = if (complete) quests.awards.lastOrNull { it.id == quest.id }?.base ?: 0 else quests.payable(quest, today)
            val left = period.daysLeft(today)
            val hint = listOfNotNull(
                item.level.label,
                (item.plan as TaskPlan.Span).let { if (it.week) "Woche" else "${it.days} Tage" },
                "$steps/$target".takeIf { target > 1 },
                "wiederholt".takeIf { (item.plan as TaskPlan.Span).repeat },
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
                coins = !complete && steps + 1 >= target,
                trailing = undo,
                modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = glideSpec()),
            )
        }
    }
}

private val TodoItem.target: Int get() = (plan as? TaskPlan.Span)?.target ?: 1

/** Verbrauchtes Budget als dünner Balken mit Zahl. */
@Composable
private fun BudgetLine(label: String, used: Int, budget: Int) {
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

private val BarColors = listOf(Color(0xFF9CF5D2), BlockColors.Green, Color(0xFF0E7A57)) // hell, mittel, dunkel

/**
 * Quest-Zeile. Abhaken: sofort gutschreiben, dann (mit Bewegung) drei grüne Pfeil-Balken mit Ease-in über die Zeile;
 * der erste macht aus [amount] (was gezahlt wird bzw. wurde) eine Münze, die zum Guthaben fliegt. Ein Antippen zählt
 * nur einmal ([TapGate]). [locked]: zählt die App selbst, nicht antippbar. [coins] = false: Schritt ohne Gutschrift.
 */
@Composable
private fun QuestRow(
    quest: Quest,
    done: Boolean,
    onToggle: () -> Unit,
    grip: (@Composable () -> Unit)? = null,
    amount: Int = quest.points,
    locked: Boolean = false,
    coins: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    modifier: Modifier = Modifier,
) {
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
            if (fx != null && fx.motion && crediting && coins && amount > 0) {
                fx.reserve(amount)
                reserved = amount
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
            .toggleable(value = done, enabled = !locked, role = Role.Checkbox, onValueChange = { tap() })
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
                (if (done) box.background(BlockColors.Green, shape) else box.border(1.5.dp, if (locked) Ink.Track else Ink.Tertiary, shape)).drawWithContent {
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
            trailing?.invoke()
            // Die Münze fliegt von hier los; die Zahl bleibt unsichtbar, bis die Balken weg sind.
            Text(
                "+$amount",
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

private fun todoHint(item: TodoItem, amount: Int, done: Boolean): String? = listOfNotNull(
    item.time?.let(::formatClock),
    item.level.label,
    taskLabel(item).takeIf { item.plan != TaskPlan.Daily || windowLabel(item) != null },
    when {
        done -> null
        amount == 0 -> "Tagesbudget voll"
        amount < item.level.xp -> "Rest vom Tagesbudget"
        else -> null
    },
).joinToString(" · ").ifEmpty { null }

/** Zeile im Bearbeiten-Modus: Uhrzeit, Name, Stufe und Plan, Pfeil. Antippen öffnet den Editor. */
@Composable
private fun TodoEditRow(item: TodoItem, today: LocalDate, grip: @Composable () -> Unit, onClick: () -> Unit) {
    Column(Modifier.clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            grip()
            Text(item.time?.let(::formatClock) ?: "--:--", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(52.dp))
            Spacer(Modifier.width(14.dp))
            Column(Modifier.weight(1f)) {
                Text(item.name, style = Type.RowTitle, color = if (item.isOver(today)) Ink.Tertiary else Ink.Primary)
                Text(
                    listOfNotNull(item.level.label, taskLabel(item), "vorbei".takeIf { item.isOver(today) }).joinToString(" · "),
                    style = Type.RowHint, color = Ink.Tertiary,
                )
            }
            Text("›", style = Type.RowTitle, color = Ink.Tertiary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/** Wann eine eigene Aufgabe dran ist, als Auswahl im Editor. */
private enum class PlanKind(val label: String) { Daily("Täglich"), Weekdays("Wochentage"), Once("Einmal"), Span("Länger") }

private fun kindOf(plan: TaskPlan) = when (plan) {
    TaskPlan.Daily -> PlanKind.Daily
    is TaskPlan.Weekdays -> PlanKind.Weekdays
    is TaskPlan.Once -> PlanKind.Once
    is TaskPlan.Span -> PlanKind.Span
}

/**
 * Editor für einen Eintrag. Mahlzeit: Name, Uhrzeit (optional), Punkte 0–10. Eigene Aufgabe: Name, Uhrzeit, Stufe
 * (Leicht/Mittel/Schwer) und wann (täglich, an Wochentagen, einmal, länger: Kalenderwoche oder n Tage, Anzahl,
 * Wiederholen). Löschen nicht bei Frühstück (braucht der Wecker).
 */
@Composable
internal fun TodoEditor(initial: TodoItem, canDelete: Boolean, onSave: (TodoItem) -> Unit, onDelete: () -> Unit, onCancel: () -> Unit, today: LocalDate = LocalDate.now()) {
    val meal = initial.isMeal
    val span = initial.plan as? TaskPlan.Span
    var name by remember { mutableStateOf(initial.name) }
    var time by remember { mutableStateOf(initial.time?.let(::formatClock).orEmpty()) }
    var points by remember { mutableStateOf(initial.points.toString()) }
    var level by remember { mutableStateOf(initial.level) }
    var kind by remember { mutableStateOf(kindOf(initial.plan)) }
    var days by remember { mutableStateOf((initial.plan as? TaskPlan.Weekdays)?.days ?: setOf(today.dayOfWeek)) }
    var date by remember { mutableStateOf(formatTaskDate((initial.plan as? TaskPlan.Once)?.date ?: today)) }
    var week by remember { mutableStateOf(span?.week ?: true) }
    var spanDays by remember { mutableStateOf((span?.days ?: 7).toString()) }
    var target by remember { mutableStateOf((span?.target ?: 1).toString()) }
    var repeat by remember { mutableStateOf(span?.repeat ?: false) }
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
        if (meal) {
            Field("Punkte (0–$MAX_TODO_POINTS)", points, { points = it.filter(Char::isDigit).take(2) }, KeyboardType.Number, mono = true)
        } else {
            val long = kind == PlanKind.Span
            SortChips(TaskLevel.entries, level, { "${it.label} ${if (long) it.longXp else it.xp}" }, title = "Stufe") { level = it }
            Spacer(Modifier.height(6.dp))
            Label("Wann")
            SortChips(PlanKind.entries, kind, { it.label }, title = "") { kind = it }
            Spacer(Modifier.height(10.dp))
            when (kind) {
                PlanKind.Daily -> Text("Jeden Tag. XP zählen zum Tagesbudget von $OWN_DAILY_BUDGET XP.", style = Type.RowHint, color = Ink.Tertiary)
                PlanKind.Weekdays -> DayChips(days) { days = it }
                else -> {}
            }
            // Zeitraum und Ausnahmen kommen nur aus einer Datei (Optionen → Tagesplan → Wochenplan) und bleiben beim Speichern.
            windowLabel(initial.copy(plan = TaskPlan.Daily)).takeIf { kind == PlanKind.Daily || kind == PlanKind.Weekdays }?.let {
                Spacer(Modifier.height(6.dp))
                Text("Aus der Datei: $it", style = Type.RowHint, color = Ink.Tertiary)
            }
            when (kind) {
                PlanKind.Daily, PlanKind.Weekdays -> {}
                PlanKind.Once -> Field("Datum (TT.MM.JJJJ)", date, { date = it }, KeyboardType.Number, mono = true)
                PlanKind.Span -> {
                    SortChips(listOf(true, false), week, { if (it) "Kalenderwoche" else "Tage" }, title = "Zeitraum") { week = it }
                    Spacer(Modifier.height(10.dp))
                    if (!week) Field("Tage (1–$MAX_SPAN_DAYS)", spanDays, { spanDays = it.filter(Char::isDigit).take(2) }, KeyboardType.Number, mono = true)
                    Field("Wie oft (1–$MAX_SPAN_TARGET, z. B. 3 = dreimal)", target, { target = it.filter(Char::isDigit).take(2) }, KeyboardType.Number, mono = true)
                    SettingRow(
                        label = "Wiederholen",
                        hint = "Danach beginnt gleich der nächste Zeitraum.",
                        value = if (repeat) "AN" else "AUS",
                        valueColor = if (repeat) BlockColors.Green else Ink.Tertiary,
                        modifier = Modifier.toggleable(repeat, role = Role.Switch) { repeat = it },
                    )
                    Text(
                        "XP beim letzten Schritt, Wochenbudget $LONG_WEEKLY_BUDGET XP. Endet spätestens mit der Saison (bis ${formatTaskDate(seasonOf(today).end)}). Verpasst: keine XP, kein Abzug.",
                        style = Type.RowHint, color = Ink.Tertiary,
                    )
                }
            }
        }
        error?.let {
            Spacer(Modifier.height(10.dp))
            Text(it, style = Type.RowHint, color = BlockColors.Red)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val parsedTime = if (time.isBlank()) null else parseClock(time)
                val p = points.toIntOrNull() ?: 0
                val onceDate = parseTaskDate(date, today)
                val n = spanDays.toIntOrNull() ?: 0
                val t = target.toIntOrNull() ?: 0
                error = when {
                    name.isBlank() -> "Bitte einen Namen eingeben."
                    time.isNotBlank() && parsedTime == null -> "Uhrzeit als HH:MM eingeben oder leer lassen."
                    meal && p > MAX_TODO_POINTS -> "Höchstens $MAX_TODO_POINTS Punkte."
                    meal -> null
                    kind == PlanKind.Weekdays && days.isEmpty() -> "Mindestens einen Wochentag wählen."
                    kind == PlanKind.Once && (onceDate == null || onceDate.isBefore(today)) -> "Datum als TT.MM.JJJJ, heute oder später."
                    kind == PlanKind.Span && !week && n !in 1..MAX_SPAN_DAYS -> "Tage von 1 bis $MAX_SPAN_DAYS."
                    kind == PlanKind.Span && t !in 1..MAX_SPAN_TARGET -> "Wie oft: 1 bis $MAX_SPAN_TARGET."
                    else -> null
                }
                if (error == null) {
                    val plan = when {
                        meal -> initial.plan
                        kind == PlanKind.Daily -> TaskPlan.Daily
                        kind == PlanKind.Weekdays -> TaskPlan.Weekdays(days)
                        kind == PlanKind.Once -> TaskPlan.Once(onceDate!!)
                        // Ein bestehender Zeitraum behält seinen Beginn (der Fortschritt hängt daran).
                        else -> TaskPlan.Span(span?.start ?: today, week, if (week) 7 else n, t, repeat)
                    }
                    onSave(initial.copy(name = name.trim(), time = parsedTime, points = if (meal) p else initial.points, level = level, plan = plan))
                }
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

/** Wochentage Mo–So zum An- und Abwählen. */
@Composable
private fun DayChips(days: Set<DayOfWeek>, onChange: (Set<DayOfWeek>) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(bottom = 12.dp), horizontalArrangement = Arrangement.SpaceBetween) {
        DayOfWeek.entries.forEach { d ->
            val on = d in days
            Column(
                Modifier.heightIn(min = 44.dp).toggleable(on, role = Role.Checkbox) { onChange(if (it) days + d else days - d) }.padding(horizontal = 4.dp),
                verticalArrangement = Arrangement.Center,
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                Label(WEEKDAY_SHORT[d.ordinal], color = if (on) Ink.Primary else Ink.Tertiary)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(18.dp).height(2.dp).background(if (on) Ink.Primary else Color.Transparent))
            }
        }
    }
}

/** Sanftes Gleiten an den neuen Platz (Ease-in-out), nur mit „Bewegung“; sonst springt die Zeile. */
@Composable
private fun glideSpec(): FiniteAnimationSpec<IntOffset>? =
    if (LocalCoinFx.current?.motion == true) tween(durationMillis = 420, easing = FastOutSlowInEasing) else null

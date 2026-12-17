package de.oscar.tagesplan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.gestures.scrollBy
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.withFrameMillis
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import de.oscar.tagesplan.data.CustomPaletteTitle
import de.oscar.tagesplan.data.Palette
import de.oscar.tagesplan.data.PaletteBlock
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.logic.DAY_MINUTES
import de.oscar.tagesplan.logic.EditResult
import de.oscar.tagesplan.logic.PlanHistory
import de.oscar.tagesplan.logic.followBlock
import de.oscar.tagesplan.logic.daySegments
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.minuteOf
import de.oscar.tagesplan.logic.moveBlock
import de.oscar.tagesplan.logic.placeBlock
import de.oscar.tagesplan.logic.removeBlock
import de.oscar.tagesplan.logic.resizeBoundary
import de.oscar.tagesplan.logic.snapMinute
import de.oscar.tagesplan.logic.timeOf
import de.oscar.tagesplan.logic.validatePlan
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import kotlinx.coroutines.delay
import java.time.LocalDateTime
import java.time.LocalTime
import kotlin.math.roundToInt

private val PerMinute = 1.6.dp // ganzer Tag = 2304 dp; 5 Minuten = 8 dp
private val Gutter = 52.dp // links: Stunden und Griffe zum Längenändern
private val PaletteWidth = 112.dp
private val TileTitle = Type.RowTitle.copy(fontSize = 14.sp)

/** Was gerade gezogen wird: ein neuer Baustein aus der Palette oder ein Block aus dem Tag. */
private sealed interface Drag {
    val title: String
    val color: Color
    val minutes: Int

    data class New(val tpl: PaletteBlock) : Drag {
        override val title get() = tpl.title
        override val color get() = tpl.color
        override val minutes get() = tpl.minutes
    }

    data class Existing(val index: Int, val block: PlanBlock, override val minutes: Int, val grab: Float) : Drag {
        override val title get() = block.title
        override val color get() = block.color
    }
}

/** Lage der Flächen, um Fingerpositionen in Uhrzeiten umzurechnen (alles relativ zur Baukasten-Fläche). */
private class Areas {
    var root: LayoutCoordinates? = null
    var day: LayoutCoordinates? = null
    var viewport: LayoutCoordinates? = null
    var trash: LayoutCoordinates? = null

    fun toRoot(c: LayoutCoordinates?, local: Offset): Offset {
        val r = root ?: return local
        return if (c != null && c.isAttached && r.isAttached) r.localPositionOf(c, local) else local
    }

    fun minuteAt(p: Offset, perMinutePx: Float): Float {
        val r = root ?: return 0f
        val d = day?.takeIf { it.isAttached && r.isAttached } ?: return 0f
        return d.localPositionOf(r, p).y / perMinutePx
    }

    fun contains(c: LayoutCoordinates?, p: Offset): Boolean {
        val r = root ?: return false
        return c != null && c.isAttached && r.isAttached && r.localBoundingBoxOf(c).contains(p)
    }
}

/**
 * Baukasten: der Tag als maßstäbliche Zeitleiste, rechts eine Palette.
 * Antippen wählt einen Block aus; nur der ausgewählte lässt sich verschieben (Griff ≡ oder lange drücken)
 * und an seinen Griffen oben und unten in der Länge ändern. So verrutscht beim Scrollen nichts.
 * Bausteine lange drücken und in den Tag ziehen (rastet in 5 Minuten ein), Ziehen auf „Löschen“ entfernt.
 * Jede Änderung geht sofort an [onPlanChange]; „Rückgängig“ nimmt sie Schritt für Schritt zurück.
 */
@Composable
fun PlanBuilder(now: LocalDateTime, plan: List<PlanBlock>, onPlanChange: (List<PlanBlock>) -> Unit, onDone: () -> Unit) {
    val haptic = LocalHapticFeedback.current
    val perMinutePx = with(LocalDensity.current) { PerMinute.toPx() }
    val scroll = rememberScrollState()
    val areas = remember { Areas() }
    val blocks = plan.sortedBy { it.start }
    var draft by remember { mutableStateOf<List<PlanBlock>?>(null) } // Vorschau beim Längenändern
    val shown = draft ?: blocks
    var drag by remember { mutableStateOf<Drag?>(null) }
    var pointer by remember { mutableStateOf(Offset.Zero) }
    var resizing by remember { mutableStateOf<Int?>(null) }
    var notice by remember { mutableStateOf<String?>(null) }
    var editing by remember { mutableStateOf<Int?>(null) }
    var selected by remember { mutableStateOf<PlanBlock?>(null) }
    var history by remember { mutableStateOf(PlanHistory()) }
    val selIndex = selected?.let { blocks.indexOf(it) }?.takeIf { it >= 0 }
    val shownSel = selected?.let { followBlock(shown, it) }

    BackHandler { if (selected != null) selected = null else onDone() }
    LaunchedEffect(Unit) { scroll.scrollTo(((minuteOf(now.toLocalTime()) - 90) * perMinutePx).roundToInt().coerceAtLeast(0)) }
    LaunchedEffect(notice) { if (notice != null) { delay(3500); notice = null } }

    // Als Funktionen: Gesten-Callbacks entstehen beim Start des Ziehens und müssen beim Loslassen den aktuellen Stand lesen.
    fun isOverTrash() = drag is Drag.Existing && areas.contains(areas.trash, pointer)
    fun targetNow(): Int? {
        val d = drag ?: return null
        if (isOverTrash() || !areas.contains(areas.viewport, pointer)) return null
        return snapMinute(areas.minuteAt(pointer, perMinutePx) - ((d as? Drag.Existing)?.grab ?: 0f))
    }
    scroll.value // lesen, damit die Zielzeit beim Auto-Scrollen neu berechnet wird
    val current = drag
    val overTrash = isOverTrash()
    val target = targetNow()
    LaunchedEffect(target) { if (target != null) haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove) }

    // Am oberen/unteren Rand der Zeitleiste rollt sie beim Ziehen langsam mit.
    LaunchedEffect(current != null) {
        if (current == null) return@LaunchedEffect
        while (true) {
            withFrameMillis { }
            val r = areas.root ?: continue
            val vp = areas.viewport?.takeIf { it.isAttached } ?: continue
            val box = r.localBoundingBoxOf(vp)
            val edge = 72 * perMinutePx / 1.6f
            val dy = when {
                pointer.x > box.right -> 0f
                pointer.y < box.top + edge -> -(box.top + edge - pointer.y) / edge * 18f
                pointer.y > box.bottom - edge -> (pointer.y - (box.bottom - edge)) / edge * 18f
                else -> 0f
            }
            if (dy != 0f) scroll.scrollBy(dy)
        }
    }

    /** Jede Änderung läuft hier durch: merkt den alten Stand fürs Rückgängig, die Auswahl folgt dem Block. */
    fun change(p: List<PlanBlock>, select: PlanBlock? = selected?.let { followBlock(p, it) }) {
        history = history.record(blocks, p)
        selected = select
        onPlanChange(p)
    }

    fun undo() {
        val (p, rest) = history.undo() ?: return
        history = rest
        selected = selected?.let { followBlock(p, it) }
        onPlanChange(p)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    fun apply(r: EditResult, select: (List<PlanBlock>) -> PlanBlock?) = when (r) {
        is EditResult.Ok -> change(r.plan, select(r.plan))
        is EditResult.Rejected -> { notice = r.reason; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }

    fun drop() {
        val d = drag ?: return
        val t = targetNow()
        val trash = isOverTrash()
        drag = null
        when {
            d is Drag.Existing && trash -> apply(removeBlock(blocks, d.index)) { null }
            t == null -> Unit
            d is Drag.New -> apply(placeBlock(blocks, d.tpl.toBlock(), t, d.minutes)) { p ->
                val i = p.indexOfFirst { it.start == timeOf(t) }
                if (d.tpl.title == CustomPaletteTitle) editing = i
                p.getOrNull(i)
            }
            d is Drag.Existing -> apply(moveBlock(blocks, d.index, t)) { p -> p.firstOrNull { it.start == timeOf(t) } }
        }
    }

    Column(Modifier.fillMaxSize()) {
        Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 4.dp, top = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Label("Baukasten")
            Spacer(Modifier.weight(1f))
            Box(
                Modifier.heightIn(min = 48.dp).clickable(enabled = history.canUndo, role = Role.Button, onClick = ::undo).padding(horizontal = 14.dp),
                contentAlignment = Alignment.Center,
            ) {
                Label("Rückgängig", color = if (history.canUndo) Ink.Secondary else Ink.Tertiary.copy(alpha = 0.4f))
            }
            Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onDone).padding(horizontal = 14.dp), contentAlignment = Alignment.Center) {
                Label("Fertig", color = Ink.Primary)
            }
        }
        val selShown = shownSel?.let { shown.indexOf(it) }?.takeIf { it >= 0 }
        ContextBar(
            notice = notice,
            block = selShown?.let { shown[it] }?.takeIf { current == null },
            end = selShown?.let { shown[(it + 1) % shown.size].start },
            onEdit = { editing = selIndex },
            onClose = { selected = null },
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        Box(Modifier.weight(1f).fillMaxWidth().onGloballyPositioned { areas.root = it }) {
            Row(Modifier.fillMaxSize()) {
                Box(Modifier.weight(1f).fillMaxHeight().onGloballyPositioned { areas.viewport = it }.verticalScroll(scroll)) {
                    Box(
                        Modifier
                            .padding(top = 12.dp, bottom = 32.dp)
                            .fillMaxWidth()
                            .height(PerMinute * DAY_MINUTES)
                            .onGloballyPositioned { areas.day = it },
                    ) {
                        HourGrid()
                        daySegments(shown).forEach { seg ->
                            val index = shown.indexOf(seg.block)
                            val isSelected = seg.block == shownSel
                            DayTile(
                                startMin = seg.startSec / 60,
                                endMin = seg.endSec / 60,
                                block = seg.block,
                                selected = isSelected,
                                faded = shownSel != null && !isSelected,
                                dimmed = (current as? Drag.Existing)?.index == index,
                                onTap = {
                                    if (isSelected) editing = index
                                    else {
                                        selected = seg.block
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                    }
                                },
                                areas = areas,
                                onPickUp = { p ->
                                    val start = minuteOf(seg.block.start)
                                    val length = Math.floorMod(minuteOf(shown[(index + 1) % shown.size].start) - start, DAY_MINUTES)
                                        .let { if (it == 0) DAY_MINUTES else it }
                                    pointer = p
                                    drag = Drag.Existing(index, seg.block, length, areas.minuteAt(p, perMinutePx) - start)
                                    haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                                },
                                onMove = { pointer += it },
                                onDrop = ::drop,
                                onCancel = { drag = null },
                                gestureKey = blocks,
                            )
                        }
                        NowLine(minuteOf(now.toLocalTime()))
                        // Griffe nur am ausgewählten Block: oben sein Start, unten der Start des nächsten.
                        if (selIndex != null && current == null && shown.size > 1) {
                            val color = blocks[selIndex].color
                            listOf(selIndex, (selIndex + 1) % blocks.size).distinct().forEach { i ->
                                BoundaryHandle(
                                    minute = minuteOf(shown[i].start),
                                    color = color,
                                    active = resizing == i,
                                    perMinutePx = perMinutePx,
                                    gestureKey = blocks,
                                    onStart = { resizing = i },
                                    onChange = { m ->
                                        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
                                        draft = resizeBoundary(blocks, i, m)
                                    },
                                    onEnd = {
                                        draft?.let { change(it) }
                                        draft = null
                                        resizing = null
                                    },
                                )
                            }
                        }
                        if (current != null && target != null) DropPreview(target, current)
                    }
                }
                PaletteColumn(
                    areas = areas,
                    onPickUp = { tpl, p ->
                        pointer = p
                        drag = Drag.New(tpl)
                        haptic.performHapticFeedback(HapticFeedbackType.LongPress)
                    },
                    onMove = { pointer += it },
                    onDrop = ::drop,
                    onCancel = { drag = null },
                )
            }
            if (current is Drag.Existing) TrashZone(overTrash, Modifier.align(Alignment.BottomEnd).onGloballyPositioned { areas.trash = it })
            if (current != null) Ghost(current, pointer, target, overTrash)
        }
    }

    editing?.let { i ->
        val b = blocks.getOrNull(i)
        if (b == null) {
            editing = null
            return@let
        }
        Dialog(onDismissRequest = { editing = null }) {
            BlockEditor(
                initial = b,
                canDelete = blocks.size > 1,
                onSave = { edited ->
                    val p = blocks.toMutableList().apply { set(i, edited) }
                    validatePlan(p) ?: run {
                        change(p, edited)
                        editing = null
                        null
                    }
                },
                onDelete = {
                    apply(removeBlock(blocks, i)) { null }
                    editing = null
                },
                onCancel = { editing = null },
            )
        }
    }
}

/**
 * Zeile unter der Kopfzeile, immer gleich hoch: abgelehnte Änderung (rot), sonst der ausgewählte Block
 * mit Uhrzeiten und „Bearbeiten“, sonst ein kurzer Hinweis.
 */
@Composable
private fun ContextBar(notice: String?, block: PlanBlock?, end: LocalTime?, onEdit: () -> Unit, onClose: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 28.dp, end = 4.dp), verticalAlignment = Alignment.CenterVertically) {
        when {
            notice != null -> Text(notice, style = Type.RowHint, color = BlockColors.Red, maxLines = 2, overflow = TextOverflow.Ellipsis)
            block != null -> {
                Box(Modifier.size(8.dp).background(block.color))
                Spacer(Modifier.width(10.dp))
                Column(Modifier.weight(1f)) {
                    Text(block.title, style = TileTitle, color = Ink.Primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                    Text(
                        "${formatClock(block.start)}–${end?.let(::formatClock) ?: ""}" +
                            (end?.let { " · ${Math.floorMod(minuteOf(it) - minuteOf(block.start), DAY_MINUTES).let { m -> if (m == 0) DAY_MINUTES else m }} MIN" } ?: ""),
                        style = Type.Clock.copy(fontSize = 11.sp),
                        color = Ink.Tertiary,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                Box(Modifier.heightIn(min = 48.dp).clickable(role = Role.Button, onClick = onEdit).padding(horizontal = 10.dp), contentAlignment = Alignment.Center) {
                    Label("Bearbeiten", color = block.color)
                }
                Box(
                    Modifier.size(44.dp).semantics { contentDescription = "Auswahl aufheben" }.clickable(role = Role.Button, onClick = onClose),
                    contentAlignment = Alignment.Center,
                ) {
                    Text("×", style = Type.RowTitle, color = Ink.Tertiary)
                }
            }
            else -> Text(
                "Block antippen zum Auswählen. Bausteine rechts lange drücken und in den Tag ziehen.",
                style = Type.RowHint,
                color = Ink.Tertiary,
                maxLines = 2,
            )
        }
    }
}

/** Stundenraster: Haarlinie je Stunde, Stunde zweistellig links. */
@Composable
private fun HourGrid() {
    for (h in 0..24) {
        val y = PerMinute * (h * 60)
        Box(Modifier.offset(y = y).padding(start = Gutter - 8.dp).fillMaxWidth().height(1.dp).background(Ink.Hairline))
        if (h < 24) Text("%02d".format(h), style = Type.Clock, color = Ink.Tertiary, modifier = Modifier.offset(x = 6.dp, y = y - 8.dp))
    }
}

@Composable
private fun NowLine(minute: Int) {
    val y = PerMinute * minute
    Box(Modifier.offset(y = y).padding(start = Gutter - 8.dp).fillMaxWidth().height(1.dp).background(Ink.Primary))
    Box(Modifier.offset(x = Gutter - 11.dp, y = y - 3.dp).width(7.dp).height(7.dp).background(Ink.Primary))
}

/**
 * Ein Stück eines Blocks in der Zeitleiste; Lage und Höhe gleiten weich nach jeder Änderung.
 * Antippen wählt aus (ausgewählt: öffnet den Editor). Verschieben nur, wenn ausgewählt: Griff ≡ sofort, sonst lange drücken.
 */
@Composable
private fun DayTile(
    startMin: Int,
    endMin: Int,
    block: PlanBlock,
    selected: Boolean,
    faded: Boolean,
    dimmed: Boolean,
    onTap: () -> Unit,
    areas: Areas,
    onPickUp: (Offset) -> Unit,
    onMove: (Offset) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
    gestureKey: Any,
) {
    val glide = spring<androidx.compose.ui.unit.Dp>(Spring.DampingRatioNoBouncy, Spring.StiffnessMediumLow)
    val top by animateDpAsState(PerMinute * startMin, glide, label = "top")
    val height by animateDpAsState(PerMinute * (endMin - startMin), glide, label = "height")
    val alpha by animateFloatAsState(
        when {
            dimmed -> 0.25f
            faded -> 0.55f
            else -> 1f
        },
        label = "alpha",
    )
    val fill by animateFloatAsState(if (selected) 0.24f else 0.10f, label = "fill")
    val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
    Row(
        Modifier
            .offset(y = top)
            .height(height)
            .fillMaxWidth()
            .padding(start = Gutter, end = 8.dp, bottom = 1.dp)
            .graphicsLayer { this.alpha = alpha }
            .onGloballyPositioned { here[0] = it }
            .background(block.color.copy(alpha = fill))
            .then(if (selected) Modifier.border(1.dp, block.color) else Modifier)
            .clipToBounds()
            .pointerInput(gestureKey) { detectTapGestures { onTap() } }
            .then(
                if (!selected) Modifier
                else Modifier.pointerInput(gestureKey) {
                    detectDragGesturesAfterLongPress(
                        onDragStart = { onPickUp(areas.toRoot(here[0], it)) },
                        onDrag = { change, amount ->
                            change.consume()
                            onMove(amount)
                        },
                        onDragEnd = onDrop,
                        onDragCancel = onCancel,
                    )
                },
            ),
    ) {
        Box(Modifier.width(if (selected) 4.dp else 3.dp).fillMaxHeight().background(block.color))
        val minutes = endMin - startMin
        if (minutes >= 12) {
            Column(Modifier.weight(1f).padding(start = 8.dp, top = 3.dp, end = 4.dp)) {
                Text(block.title, style = TileTitle, color = Ink.Primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
                if (minutes >= 30) {
                    Text(
                        "${formatClock(timeOf(startMin))}–${formatClock(timeOf(endMin))}",
                        style = Type.Clock.copy(fontSize = 11.sp),
                        color = Ink.Tertiary,
                    )
                }
            }
        } else {
            Spacer(Modifier.weight(1f))
        }
        // Griff rechts, nur am ausgewählten Block: sofort ziehen verschiebt ihn (ohne langes Drücken).
        if (selected) {
            val gripAt = remember { arrayOfNulls<LayoutCoordinates>(1) }
            Box(
                Modifier
                    .width(40.dp)
                    .fillMaxHeight()
                    .onGloballyPositioned { gripAt[0] = it }
                    .semantics { contentDescription = "${block.title} verschieben" }
                    .pointerInput(gestureKey) {
                        detectDragGestures(
                            onDragStart = { onPickUp(areas.toRoot(gripAt[0], it)) },
                            onDrag = { change, amount ->
                                change.consume()
                                onMove(amount)
                            },
                            onDragEnd = onDrop,
                            onDragCancel = onCancel,
                        )
                    },
                contentAlignment = Alignment.Center,
            ) {
                GripLines(block.color)
            }
        }
    }
}

/** Drei kurze Striche: Zeichen für „hier anfassen und ziehen“ (Baukasten, To-do-Liste). */
@Composable
internal fun GripLines(color: Color) {
    Column(verticalArrangement = Arrangement.spacedBy(3.dp)) {
        repeat(3) { Box(Modifier.width(14.dp).height(2.dp).background(color)) }
    }
}

/**
 * Griff an einer Grenze des ausgewählten Blocks: ein Balken mittig auf der Kante, senkrecht ziehen verlegt die Grenze
 * (rastet in 5 Minuten ein, beide Nachbarn passen sich an). Die Uhrzeit steht links im Rand.
 */
@Composable
private fun BoundaryHandle(
    minute: Int,
    color: Color,
    active: Boolean,
    perMinutePx: Float,
    gestureKey: Any,
    onStart: () -> Unit,
    onChange: (Int) -> Unit,
    onEnd: () -> Unit,
) {
    val y = PerMinute * minute
    Box(
        Modifier.offset(y = y - 18.dp).fillMaxWidth().height(36.dp).padding(start = Gutter, end = 48.dp),
        contentAlignment = Alignment.Center,
    ) {
        Box(
            Modifier
                .width(88.dp)
                .height(36.dp)
                .semantics { contentDescription = "Grenze ${formatClock(timeOf(minute))} verschieben" }
                .pointerInput(gestureKey) {
                    var origin = 0
                    var moved = 0f
                    var last = -1
                    detectVerticalDragGestures(
                        onDragStart = {
                            origin = minute
                            moved = 0f
                            last = minute
                            onStart()
                        },
                        onVerticalDrag = { change, dy ->
                            change.consume()
                            moved += dy
                            val m = snapMinute(origin + moved / perMinutePx)
                            if (m != last) {
                                last = m
                                onChange(m)
                            }
                        },
                        onDragEnd = onEnd,
                        onDragCancel = onEnd,
                    )
                },
            contentAlignment = Alignment.Center,
        ) {
            Box(
                Modifier
                    .background(Ink.Background)
                    .padding(horizontal = 3.dp, vertical = 3.dp)
                    .width(if (active) 44.dp else 32.dp)
                    .height(4.dp)
                    .background(if (active) Ink.Primary else color),
            )
        }
    }
    Text(
        formatClock(timeOf(minute)),
        style = Type.Clock,
        color = if (active) Ink.Primary else color,
        modifier = Modifier.offset(x = 2.dp, y = y - 8.dp).background(Ink.Background).padding(horizontal = 2.dp),
    )
}

/** Zeigt, wo der gezogene Baustein landet: Rahmen in seiner Farbe mit Startzeit. */
@Composable
private fun DropPreview(minute: Int, drag: Drag) {
    val visible = drag.minutes.coerceAtMost(DAY_MINUTES - minute)
    Box(
        Modifier
            .offset(y = PerMinute * minute)
            .height(PerMinute * visible)
            .fillMaxWidth()
            .padding(start = Gutter, end = 8.dp)
            .background(drag.color.copy(alpha = 0.16f))
            .border(1.5.dp, drag.color),
    )
    Text(
        formatClock(timeOf(minute)),
        style = Type.Clock,
        color = drag.color,
        modifier = Modifier.offset(x = 2.dp, y = PerMinute * minute - 8.dp).background(Ink.Background).padding(horizontal = 2.dp),
    )
}

/** Palette am rechten Rand: Bausteine lange drücken und herausziehen. */
@Composable
private fun PaletteColumn(
    areas: Areas,
    onPickUp: (PaletteBlock, Offset) -> Unit,
    onMove: (Offset) -> Unit,
    onDrop: () -> Unit,
    onCancel: () -> Unit,
) {
    Column(
        Modifier
            .width(PaletteWidth)
            .fillMaxHeight()
            .background(Ink.Surface)
            .verticalScroll(rememberScrollState())
            .padding(start = 10.dp, end = 10.dp, top = 12.dp, bottom = 120.dp),
    ) {
        Label("Bausteine")
        Spacer(Modifier.height(10.dp))
        Palette.forEach { tpl ->
            val here = remember { arrayOfNulls<LayoutCoordinates>(1) }
            Row(
                Modifier
                    .padding(bottom = 6.dp)
                    .fillMaxWidth()
                    .heightIn(min = 48.dp)
                    .onGloballyPositioned { here[0] = it }
                    .background(Ink.Background)
                    .pointerInput(tpl) {
                        detectDragGesturesAfterLongPress(
                            onDragStart = { onPickUp(tpl, areas.toRoot(here[0], it)) },
                            onDrag = { change, amount ->
                                change.consume()
                                onMove(amount)
                            },
                            onDragEnd = onDrop,
                            onDragCancel = onCancel,
                        )
                    },
            ) {
                Box(Modifier.width(3.dp).heightIn(min = 48.dp).background(tpl.color))
                Column(Modifier.padding(start = 8.dp, top = 6.dp, bottom = 6.dp)) {
                    Text(tpl.title, style = TileTitle.copy(fontSize = 13.sp), color = Ink.Primary, maxLines = 2)
                    Text("${tpl.minutes} MIN", style = Type.Clock.copy(fontSize = 10.sp), color = Ink.Tertiary)
                }
            }
        }
    }
}

/** Ablagefläche unten rechts, nur beim Ziehen eines Blocks aus dem Tag. */
@Composable
private fun TrashZone(hot: Boolean, modifier: Modifier) {
    Box(
        modifier
            .padding(8.dp)
            .width(PaletteWidth - 16.dp)
            .height(96.dp)
            .background(BlockColors.Red.copy(alpha = if (hot) 0.22f else 0.08f))
            .border(1.dp, BlockColors.Red.copy(alpha = if (hot) 1f else 0.45f)),
        contentAlignment = Alignment.Center,
    ) {
        Label("Löschen", color = BlockColors.Red)
    }
}

/** Was am Finger hängt: Name, Dauer und wohin es geht. */
@Composable
private fun Ghost(drag: Drag, pointer: Offset, target: Int?, overTrash: Boolean) {
    val density = LocalDensity.current
    val lift by animateFloatAsState(1.04f, label = "lift")
    Row(
        Modifier
            .offset { IntOffset((pointer.x - with(density) { 150.dp.toPx() }).roundToInt().coerceAtLeast(0), (pointer.y - with(density) { 64.dp.toPx() }).roundToInt()) }
            .graphicsLayer { scaleX = lift; scaleY = lift }
            .width(140.dp)
            .background(Ink.Surface)
            .border(1.dp, if (overTrash) BlockColors.Red else drag.color),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.width(3.dp).height(44.dp).background(drag.color))
        Column(Modifier.padding(horizontal = 8.dp)) {
            Text(drag.title, style = TileTitle, color = Ink.Primary, maxLines = 1, overflow = TextOverflow.Ellipsis)
            Text(
                when {
                    overTrash -> "LÖSCHEN"
                    target != null -> "${formatClock(timeOf(target))} · ${drag.minutes} MIN"
                    else -> "${drag.minutes} MIN"
                },
                style = Type.Clock.copy(fontSize = 11.sp),
                color = if (overTrash) BlockColors.Red else Ink.Secondary,
            )
        }
    }
}

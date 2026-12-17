/*
 * Baukasten: Tag per Drag and Drop bearbeiten.
 */
package de.oscar.tagesplan.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.ui.semantics.Role
import de.oscar.tagesplan.global.logik.PlanEditing.followBlock
import de.oscar.tagesplan.global.logik.PlanHistory
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.hapticfeedback.HapticFeedbackType
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalHapticFeedback
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.compose.ui.window.Dialog
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.EditResult
import de.oscar.tagesplan.global.logik.PlanClock.daySegments
import de.oscar.tagesplan.global.logik.PlanCodec.validatePlan
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import de.oscar.tagesplan.global.logik.PlanEditing.moveBlock
import de.oscar.tagesplan.global.logik.PlanEditing.placeBlock
import de.oscar.tagesplan.global.logik.PlanEditing.removeBlock
import de.oscar.tagesplan.global.logik.PlanEditing.resizeBoundary
import de.oscar.tagesplan.global.logik.PlanEditing.snapMinute
import de.oscar.tagesplan.global.logik.PlanEditing.timeOf
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.tagesplan.daten.CustomPaletteTitle
import de.oscar.tagesplan.tagesplan.daten.PaletteBlock
import java.time.LocalDateTime
import kotlin.math.roundToInt
import kotlinx.coroutines.delay

internal val PerMinute = 1.6.dp // ganzer Tag = 2304 dp; 5 Minuten = 8 dp

internal val Gutter = 52.dp // links: Stunden und Griffe zum Längenändern

/** Breite der Palette rechts */
internal val PaletteWidth = 112.dp

/** Schrift der Blocknamen im Baukasten */
internal val TileTitle = Type.RowTitle.copy(fontSize = 14.sp)

/** Was gerade gezogen wird: ein neuer Baustein aus der Palette oder ein Block aus dem Tag. */
internal sealed interface Drag {
    val title: String
    val color: Color
    val minutes: Int

    /**
     * Neuer Baustein aus der Palette.
     *
     * @property tpl Baustein aus der Palette
     */
    data class New(val tpl: PaletteBlock) : Drag {
        override val title get() = tpl.title
        override val color get() = tpl.color
        override val minutes get() = tpl.minutes
    }

    /**
     * Vorhandener Block, der verschoben wird.
     *
     * @property index laufende Nummer (ab 0)
     * @property block Block des Tagesplans
     * @property minutes Länge in Minuten
     * @property grab Abstand vom Blockanfang zum Finger
     */
    data class Existing(val index: Int, val block: PlanBlock, override val minutes: Int, val grab: Float) : Drag {
        override val title get() = block.title
        override val color get() = block.color
    }
}

/** Lage der Flächen, um Fingerpositionen in Uhrzeiten umzurechnen (alles relativ zur Baukasten-Fläche). */
internal class Areas {
    var root: LayoutCoordinates? = null
    var day: LayoutCoordinates? = null
    var viewport: LayoutCoordinates? = null
    var trash: LayoutCoordinates? = null

    /**
     * Rechnet einen Punkt ins Wurzel-Koordinatensystem um.
     *
     * @param c Lage der Fläche
     * @param local Punkt im lokalen Koordinatensystem
     * @return Punkt
     */
    fun toRoot(c: LayoutCoordinates?, local: Offset): Offset {
        val r = root ?: return local
        return if (c != null && c.isAttached && r.isAttached) r.localPositionOf(c, local) else local
    }

    /**
     * Uhrzeit unter einem Punkt.
     *
     * @param p Punkt
     * @param perMinutePx Höhe einer Minute in px
     * @return Minuten
     */
    fun minuteAt(p: Offset, perMinutePx: Float): Float {
        val r = root ?: return 0f
        val d = day?.takeIf { it.isAttached && r.isAttached } ?: return 0f
        return d.localPositionOf(r, p).y / perMinutePx
    }

    /**
     * Ob ein Punkt auf einer Fläche liegt.
     *
     * @param c Lage der Fläche
     * @param p Punkt
     * @return true bei Treffer
     */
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
 *
 * @param now aktueller Zeitpunkt
 * @param plan Blöcke des Tagesplans
 * @param onPlanChange wird mit dem geänderten Plan aufgerufen
 * @param onDone wird nach Abschluss aufgerufen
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
    // Was gerade gezogen wird; null = nichts
    var drag by remember { mutableStateOf<Drag?>(null) }
    // Fingerposition relativ zur Baukasten-Fläche
    var pointer by remember { mutableStateOf(Offset.Zero) }
    // Index der gezogenen Grenze
    var resizing by remember { mutableStateOf<Int?>(null) }
    // Meldung einer abgelehnten Änderung
    var notice by remember { mutableStateOf<String?>(null) }
    // Index des Blocks im Editor
    var editing by remember { mutableStateOf<Int?>(null) }
    // Ausgewählter Block
    var selected by remember { mutableStateOf<PlanBlock?>(null) }
    // Rückgängig-Liste
    var history by remember { mutableStateOf(PlanHistory()) }
    val selIndex = selected?.let { blocks.indexOf(it) }?.takeIf { it >= 0 }
    val shownSel = selected?.let { followBlock(shown, it) } // in der Vorschau beim Längenändern
    // Zurück hebt zuerst die Auswahl auf.
    BackHandler { if (selected != null) selected = null else onDone() }

    LaunchedEffect(Unit) { scroll.scrollTo(((minuteOf(now.toLocalTime()) - 90) * perMinutePx).roundToInt().coerceAtLeast(0)) }
    LaunchedEffect(notice) { if (notice != null) { delay(3500); notice = null } }

    // Als Funktionen: Gesten-Callbacks entstehen beim Start des Ziehens und müssen beim Loslassen den aktuellen Stand lesen.
    /**
     * Ob der gezogene Block über „Löschen“ liegt.
     *
     * @return true, wenn ja
     */
    fun isOverTrash() = drag is Drag.Existing && areas.contains(areas.trash, pointer)
    /**
     * Zielzeit unter dem Finger.
     *
     * @return Minute oder null
     */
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

    /**
     * Jede Änderung läuft hier durch: merkt den alten Stand fürs Rückgängig.
     *
     * @param p neuer Plan
     * @param select danach ausgewählter Block; ohne Angabe folgt die Auswahl dem Block
     */
    fun change(p: List<PlanBlock>, select: PlanBlock? = selected?.let { followBlock(p, it) }) {
        history = history.record(blocks, p)
        selected = select
        onPlanChange(p)
    }

    /** Nimmt die letzte Änderung zurück. */
    fun undo() {
        val (p, rest) = history.undo() ?: return
        history = rest
        selected = selected?.let { followBlock(p, it) }
        onPlanChange(p)
        haptic.performHapticFeedback(HapticFeedbackType.TextHandleMove)
    }

    /**
     * Übernimmt ein Ergebnis oder zeigt die Ablehnung.
     *
     * @param r Ergebnis der Änderung
     * @param select liefert aus dem neuen Plan den danach ausgewählten Block
     */
    fun apply(r: EditResult, select: (List<PlanBlock>) -> PlanBlock?) = when (r) {
        is EditResult.Ok -> change(r.plan, select(r.plan))
        is EditResult.Rejected -> { notice = r.reason; haptic.performHapticFeedback(HapticFeedbackType.LongPress) }
    }

    /** Führt das Loslassen aus. */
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
                                dimmed = (current as? Drag.Existing)?.index == index,
                                selected = isSelected,
                                faded = shownSel != null && !isSelected,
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

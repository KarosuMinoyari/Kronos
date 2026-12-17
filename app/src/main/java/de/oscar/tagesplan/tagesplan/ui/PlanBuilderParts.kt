/*
 * Einzelteile des Baukastens.
 */
package de.oscar.tagesplan.tagesplan.ui

import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import java.time.LocalTime
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.clickable
import androidx.compose.animation.core.Spring
import androidx.compose.animation.core.animateDpAsState
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.spring
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectDragGestures
import androidx.compose.foundation.gestures.detectDragGesturesAfterLongPress
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.snapMinute
import de.oscar.tagesplan.global.logik.PlanEditing.timeOf
import de.oscar.tagesplan.global.ui.GripLines
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.tagesplan.daten.Palette
import de.oscar.tagesplan.tagesplan.daten.PaletteBlock
import kotlin.math.roundToInt

/** Stundenraster: Haarlinie je Stunde, Stunde zweistellig links. */
@Composable
internal fun HourGrid() {
    for (h in 0..24) {
        val y = PerMinute * (h * 60)
        Box(Modifier.offset(y = y).padding(start = Gutter - 8.dp).fillMaxWidth().height(1.dp).background(Ink.Hairline))
        if (h < 24) Text("%02d".format(h), style = Type.Clock, color = Ink.Tertiary, modifier = Modifier.offset(x = 6.dp, y = y - 8.dp))
    }
}

/**
 * Strich bei der aktuellen Uhrzeit.
 *
 * @param minute Minute seit Mitternacht
 */
@Composable
internal fun NowLine(minute: Int) {
    val y = PerMinute * minute
    Box(Modifier.offset(y = y).padding(start = Gutter - 8.dp).fillMaxWidth().height(1.dp).background(Ink.Primary))
    Box(Modifier.offset(x = Gutter - 11.dp, y = y - 3.dp).width(7.dp).height(7.dp).background(Ink.Primary))
}

/**
 * Ein Stück eines Blocks in der Zeitleiste; Lage und Höhe gleiten weich nach jeder Änderung. Antippen wählt aus
 * (ausgewählt: öffnet den Editor). Verschieben geht nur ausgewählt: Griff ≡ sofort, sonst lange drücken.
 *
 * @param startMin Beginn in Minuten
 * @param endMin Ende in Minuten
 * @param block Block des Tagesplans
 * @param dimmed true = wird gerade gezogen
 * @param selected true = ausgewählt
 * @param faded true = ein anderer Block ist ausgewählt
 * @param onTap wird beim Antippen aufgerufen
 * @param areas Lage der Flächen
 * @param onPickUp wird beim Aufheben aufgerufen
 * @param onMove wird bei jeder Bewegung des Fingers aufgerufen
 * @param onDrop wird beim Loslassen aufgerufen
 * @param onCancel wird beim Abbrechen aufgerufen
 * @param gestureKey Schlüssel, bei dessen Wechsel die Geste neu startet
 */
@Composable
internal fun DayTile(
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

/**
 * Griff an einer Grenze des ausgewählten Blocks: Balken mittig auf der Kante, senkrecht ziehen verlegt die Grenze
 * (rastet in 5 Minuten ein, beide Nachbarn passen sich an). Die Uhrzeit steht links im Rand.
 *
 * @param minute Minute seit Mitternacht
 * @param color Farbe des ausgewählten Blocks
 * @param active true = wird gerade gezogen
 * @param perMinutePx Höhe einer Minute in px
 * @param gestureKey Schlüssel, bei dessen Wechsel die Geste neu startet
 * @param onStart wird beim Beginn des Ziehens aufgerufen
 * @param onChange wird mit dem neuen Wert aufgerufen
 * @param onEnd wird beim Loslassen aufgerufen
 */
@Composable
internal fun BoundaryHandle(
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

/**
 * Zeigt, wo der gezogene Baustein landet: Rahmen in seiner Farbe mit Startzeit.
 *
 * @param minute Minute seit Mitternacht
 * @param drag was gerade gezogen wird
 */
@Composable
internal fun DropPreview(minute: Int, drag: Drag) {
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

/**
 * Palette am rechten Rand: Bausteine lange drücken und herausziehen.
 *
 * @param areas Lage der Ablageflächen
 * @param onPickUp wird beim Aufnehmen aufgerufen
 * @param onMove wird bei jeder Bewegung des Fingers aufgerufen
 * @param onDrop wird beim Loslassen aufgerufen
 * @param onCancel wird beim Abbrechen aufgerufen
 */
@Composable
internal fun PaletteColumn(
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

/**
 * Ablagefläche unten rechts, nur beim Ziehen eines Blocks aus dem Tag.
 *
 * @param hot true = Finger ist darüber
 * @param modifier Compose-Modifier
 */
@Composable
internal fun TrashZone(hot: Boolean, modifier: Modifier) {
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

/**
 * Was am Finger hängt: Name, Dauer und wohin es geht.
 *
 * @param drag was gerade gezogen wird
 * @param pointer Lage des Fingers
 * @param target Zielzeit in Minuten, null = ungültig
 * @param overTrash true = Finger über „Löschen“
 */
@Composable
internal fun Ghost(drag: Drag, pointer: Offset, target: Int?, overTrash: Boolean) {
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

/**
 * Zeile unter der Kopfzeile, immer gleich hoch: abgelehnte Änderung (rot), sonst der ausgewählte Block mit
 * Uhrzeiten und „Bearbeiten“, sonst ein kurzer Hinweis.
 *
 * @param notice Meldung einer abgelehnten Änderung
 * @param block ausgewählter Block
 * @param end sein Ende
 * @param onEdit öffnet den Editor
 * @param onClose hebt die Auswahl auf
 */
@Composable
internal fun ContextBar(notice: String?, block: PlanBlock?, end: LocalTime?, onEdit: () -> Unit, onClose: () -> Unit) {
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

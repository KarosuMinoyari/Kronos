/*
 * Quest-Zeile mit Abhak-Animation und Ziehgriff.
 */
package de.oscar.tagesplan.quests.ui

import android.os.SystemClock
import androidx.compose.animation.core.FastOutSlowInEasing
import androidx.compose.animation.core.FiniteAnimationSpec
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectVerticalDragGestures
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
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.LayoutCoordinates
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.layout.positionInRoot
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.logik.QuestFx.FX_ROW_MS
import de.oscar.tagesplan.global.logik.QuestFx.FX_TAP_LOCK_MS
import de.oscar.tagesplan.global.logik.QuestFx.barAlpha
import de.oscar.tagesplan.global.logik.QuestFx.barProgress
import de.oscar.tagesplan.global.logik.QuestFx.barTipInRow
import de.oscar.tagesplan.global.logik.QuestFx.easeInOut
import de.oscar.tagesplan.global.logik.TapGate
import de.oscar.tagesplan.global.logik.Transitions.FX_REVERSE_MS
import de.oscar.tagesplan.global.ui.GripLines
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.global.ui.ticker
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch

private val BarColors = listOf(Color(0xFF9CF5D2), BlockColors.Green, Color(0xFF0E7A57)) // hell, mittel, dunkel

/**
 * Quest-Zeile. Abhaken: sofort gutschreiben, dann (mit Bewegung) drei grüne Pfeil-Balken mit Ease-in über die Zeile;
 * der erste macht aus der Zahl eine Münze, die zum Guthaben fliegt. Ein Antippen zählt nur einmal ([TapGate]).
 *
 * @param quest Quest
 * @param done true = bereits erledigt
 * @param onToggle wird beim Ab- und Anwählen aufgerufen
 * @param grip Ziehgriff links, null = keiner
 * @param amount angezeigte XP: was gezahlt wird bzw. wurde (Budget)
 * @param coins false = Antippen ist nur ein Schritt ohne Gutschrift
 * @param trailing Zusatz vor der Zahl, null = keiner
 * @param locked true = zählt die App selbst, nicht antippbar
 * @param modifier Compose-Modifier
 */
@Composable
internal fun QuestRow(
    quest: Quest,
    done: Boolean,
    onToggle: () -> Unit,
    grip: (@Composable () -> Unit)? = null,
    amount: Int = quest.points,
    coins: Boolean = true,
    trailing: (@Composable () -> Unit)? = null,
    locked: Boolean = false,
    modifier: Modifier = Modifier,
) {
    val fx = LocalCoinFx.current
    val scope = rememberCoroutineScope()
    val gate = remember { TapGate() }
    // Beginn der Abhak-Animation; null = keine läuft
    var startedAt by remember { mutableStateOf<Long?>(null) }
    var elapsed by remember { mutableLongStateOf(0L) }
    // true = Münze ist losgeflogen, die Punktezahl bleibt leer
    var coinGone by remember { mutableStateOf(false) }
    var reserved by remember { mutableIntStateOf(0) }
    // Fortschritt der Rücknahme-Animation; null = keine läuft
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
 *
 * @param onStart wird beim Beginn des Ziehens aufgerufen
 * @param onDrag wird mit dem Ziehweg aufgerufen
 * @param onEnd wird beim Loslassen aufgerufen
 */
@Composable
internal fun DragGrip(onStart: () -> Unit, onDrag: (Float) -> Unit, onEnd: () -> Unit) {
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

/**
 * Sanftes Gleiten an den neuen Platz (Ease-in-out), nur mit „Bewegung“; sonst springt die Zeile.
 *
 * @return Animation oder null
 */
@Composable
internal fun glideSpec(): FiniteAnimationSpec<IntOffset>? =
    if (LocalCoinFx.current?.motion == true) tween(durationMillis = 420, easing = FastOutSlowInEasing) else null

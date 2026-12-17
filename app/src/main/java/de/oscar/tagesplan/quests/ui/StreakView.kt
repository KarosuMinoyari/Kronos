/*
 * Streak-Kalender und Punkte-Graph.
 */
package de.oscar.tagesplan.quests.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.PathEffect
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.RatingRules.STREAK_THRESHOLD
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.quests.logik.StreakData.RATING_GRAPH_DAYS
import de.oscar.tagesplan.quests.logik.StreakData.ratingSeries
import de.oscar.tagesplan.quests.logik.StreakData.streakCalendar
import de.oscar.tagesplan.quests.logik.StreakDay
import java.time.LocalDate

/** Flamme im 24er-Raster. */
internal const val FLAME = "M12 21 C7.5 21 5 18 5 14.5 C5 10.5 8.5 8.5 9 4 C11.5 6 12.8 8.8 12.2 11 C13.6 10.4 14.6 9 14.6 7.4 C17.6 10 19 12.6 19 15 C19 18.5 16.5 21 12 21 Z"

/** Spaltenköpfe des Streak-Kalenders */
private val WEEKDAYS = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

/**
 * Streak-Ansicht (seit 1.31.0): Wochen Mo–So, je Tag eine Flamme, die ab Note B ([GRADE_B_MIN] Punkte) leuchtet;
 * darunter die Tagespunkte der letzten [RATING_GRAPH_DAYS] Tage mit einer Linie bei [STREAK_THRESHOLD]. Statisch (kein Takt).
 *
 * @param ratings Tagespunkte je Datum
 * @param today heutiges Datum
 */
@Composable
internal fun StreakOverview(ratings: Map<LocalDate, Int>, today: LocalDate) {
    val weeks = remember(ratings, today) { streakCalendar(today, ratings) }
    val series = remember(ratings, today) { ratingSeries(today, ratings) }
    val flame = remember { PathParser().parsePathString(FLAME).toPath() }
    Spacer(Modifier.height(28.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label("Streak-Kalender")
        Spacer(Modifier.weight(1f))
        Label("Flamme ab Note B", color = Ink.Tertiary)
    }
    Spacer(Modifier.height(10.dp))
    Row(Modifier.fillMaxWidth()) { WEEKDAYS.forEach { Text(it, style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.weight(1f)) } }
    weeks.forEach { week ->
        Row(Modifier.fillMaxWidth().height(30.dp), verticalAlignment = Alignment.CenterVertically) {
            week.forEach { d -> Box(Modifier.weight(1f)) { FlameMark(d, flame) } }
        }
    }
    Spacer(Modifier.height(22.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label("Punkte, letzte $RATING_GRAPH_DAYS Tage")
        Spacer(Modifier.weight(1f))
        Label("Linie: $STREAK_THRESHOLD", color = Ink.Tertiary)
    }
    Spacer(Modifier.height(10.dp))
    RatingGraph(series)
    if (series.all { it == null }) {
        Text("Noch keine bewerteten Tage. Jeder Tag wird nach seinem Ende bewertet.", style = Type.RowHint, color = Ink.Tertiary)
    }
}

/**
 * Zeichnet die Flamme eines Kalendertags.
 *
 * @param d Tag im Kalender
 * @param flame Umriss der Flamme
 */
@Composable
internal fun FlameMark(d: StreakDay, flame: Path) {
    val text = when {
        d.future -> "${d.day.dayOfMonth}., noch offen"
        d.total == null -> "${d.day.dayOfMonth}., nicht bewertet"
        else -> "${d.day.dayOfMonth}., ${d.total} Punkte" + if (d.lit) ", Flamme" else ""
    }
    Canvas(Modifier.size(22.dp).semantics { contentDescription = text }) {
        scale(size.width / 24f, pivot = Offset.Zero) {
            when {
                d.lit -> {
                    drawPath(flame, Brush.verticalGradient(listOf(BlockColors.Yellow, BlockColors.Orange, BlockColors.Red), startY = 4f, endY = 21f))
                    drawPath(flame, BlockColors.Yellow, style = Stroke(1.2f, join = StrokeJoin.Round))
                }
                d.future -> drawPath(flame, Ink.Hairline, style = Stroke(1.2f, join = StrokeJoin.Round))
                else -> drawPath(flame, if (d.rated) Ink.Tertiary else Ink.Track, style = Stroke(1.4f, join = StrokeJoin.Round))
            }
        }
    }
}

/**
 * Linie der Tagespunkte (0–100), Lücken bei unbewerteten Tagen, gestrichelte Linie bei der Streak-Schwelle.
 *
 * @param series Punkte je Tag, null = unbewertet
 */
@Composable
private fun RatingGraph(series: List<Int?>) {
    Canvas(Modifier.fillMaxWidth().height(120.dp)) {
        val n = series.size
        val dx = size.width / (n - 1).coerceAtLeast(1)
        /**
         * Höhe eines Punktwerts im Graph.
         *
         * @param v Wert
         * @return y in px
         */
        fun y(v: Int) = size.height * (1f - v / 100f)
        drawLine(Ink.Hairline, Offset(0f, size.height), Offset(size.width, size.height), 1.dp.toPx())
        val ty = y(STREAK_THRESHOLD)
        drawLine(BlockColors.Orange.copy(alpha = 0.7f), Offset(0f, ty), Offset(size.width, ty), 1.dp.toPx(), pathEffect = PathEffect.dashPathEffect(floatArrayOf(6.dp.toPx(), 4.dp.toPx())))
        val path = Path()
        var open = false
        series.forEachIndexed { i, v ->
            if (v == null) { open = false; return@forEachIndexed }
            val p = Offset(i * dx, y(v))
            if (open) path.lineTo(p.x, p.y) else path.moveTo(p.x, p.y)
            open = true
        }
        drawPath(path, BlockColors.Cyan, style = Stroke(2.dp.toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round))
        series.forEachIndexed { i, v ->
            if (v != null) drawCircle(if (v >= STREAK_THRESHOLD) BlockColors.Orange else Ink.Secondary, 2.5.dp.toPx(), Offset(i * dx, y(v)))
        }
    }
}

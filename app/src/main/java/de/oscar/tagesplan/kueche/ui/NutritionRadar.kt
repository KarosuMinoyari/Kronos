/*
 * Netzdiagramm der Nährwerte.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.tween
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.logik.CookedMeal
import de.oscar.tagesplan.kueche.logik.Facts
import de.oscar.tagesplan.kueche.logik.Food
import de.oscar.tagesplan.kueche.logik.MealRecord
import de.oscar.tagesplan.kueche.logik.Nutrient
import de.oscar.tagesplan.kueche.logik.NutritionRules.NUTRIENT_LOW_SHARE
import de.oscar.tagesplan.kueche.logik.NutritionRules.NUTRITION_DAYS
import de.oscar.tagesplan.kueche.logik.NutritionRules.NUTRITION_MEAL_SHARE
import de.oscar.tagesplan.kueche.logik.NutritionRules.formatNutrient
import de.oscar.tagesplan.kueche.logik.NutritionRules.suggestFoods
import de.oscar.tagesplan.kueche.logik.OverviewStats.calendarWeekShares
import de.oscar.tagesplan.kueche.logik.RadarMath.RADAR_MIN_AXES
import de.oscar.tagesplan.kueche.logik.RadarMath.RADAR_RINGS
import de.oscar.tagesplan.kueche.logik.RadarMath.radarDirection
import de.oscar.tagesplan.kueche.logik.RadarMath.radarLabel
import de.oscar.tagesplan.kueche.logik.RadarMath.radarPercent
import de.oscar.tagesplan.kueche.logik.RadarMath.radarRadius
import de.oscar.tagesplan.kueche.logik.RadarMath.radarReach
import de.oscar.tagesplan.kueche.logik.RadarMath.radarStatus
import de.oscar.tagesplan.kueche.logik.RadarStatus
import java.time.LocalDate
import kotlin.math.roundToInt

/**
 * Netzdiagramm der Kalenderwoche von [day]. Eine Ecke antippen zeigt Ist, Wochenziel und passende Zutaten.
 *
 * @param meals gekochte Mahlzeiten
 * @param day betroffener Tag
 * @param table Nährwerttabelle
 * @param refs Richtwerte je Nährstoff
 * @param preferred bevorzugte Zutaten
 * @param onList Zutaten, die schon auf der Einkaufsliste stehen
 * @param motion true, wenn Bewegung erlaubt ist
 * @param facts eigene Werte je Zutat
 * @param records eingetragene Mahlzeiten
 * @param kcalGoal Kalorienziel pro Tag
 * @param onAdd wird zum Hinzufügen aufgerufen
 */
@Composable
internal fun NutritionOverview(
    meals: List<CookedMeal>,
    day: LocalDate,
    table: List<Food>,
    refs: Map<Nutrient, Double>,
    preferred: List<String>,
    onList: Set<String>,
    motion: Boolean,
    facts: Map<String, Facts>,
    records: List<MealRecord>,
    kcalGoal: Int,
    onAdd: (Food) -> Unit,
) {
    // Angetippte Ecke; null = Vorschläge für die knappsten
    var selected by rememberSaveable { mutableStateOf<Nutrient?>(null) }
    val shares = remember(meals, day, table, refs, facts, records, kcalGoal) { calendarWeekShares(meals, day, table, refs, facts, records, kcalGoal) }
    Column {
        if (Nutrient.entries.size < RADAR_MIN_AXES) NutrientBars(shares) else Radar(shares, motion, selected) { selected = if (selected == it) null else it }
        selected?.let { pick ->
            val target = refs.getValue(pick) * NUTRITION_DAYS * NUTRITION_MEAL_SHARE
            val share = shares.getValue(pick)
            Spacer(Modifier.height(10.dp))
            Text(pick.title, style = Type.RowTitle, color = Ink.Primary)
            Text("Ist ${formatNutrient(pick, share * target)} · Ziel ${formatNutrient(pick, target)} · ${radarPercent(share)} %", style = Type.Clock, color = Ink.Secondary)
            Suggestions("Gute Quellen:", suggestFoods(pick, table, preferred), onList, onAdd)
        }
    }
}

/**
 * Vorschläge von Zutaten als antippbare Chips.
 *
 * @param title Titel
 * @param foods vorgeschlagene Zutaten
 * @param onList Zutaten, die schon auf der Einkaufsliste stehen
 * @param onAdd wird zum Hinzufügen aufgerufen
 */
@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun Suggestions(title: String, foods: List<Food>, onList: Set<String>, onAdd: (Food) -> Unit) {
    Spacer(Modifier.height(10.dp))
    Text(title, style = Type.RowHint, color = Ink.Secondary)
    FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp)) {
        foods.forEach { f ->
            if (f.name.lowercase() in onList) Text("${f.name} ✓", style = Type.RowHint, color = BlockColors.Green, modifier = Modifier.padding(vertical = 12.dp))
            else TextAction("+ ${f.name}", BlockColors.Green) { onAdd(f) }
        }
    }
}

/**
 * Farbe zum Status einer Prozentzahl.
 *
 * @param percent Wert in Prozent
 * @return Farbe
 */
private fun statusColor(percent: Int) = when (radarStatus(percent)) {
    RadarStatus.Low -> BlockColors.Red
    RadarStatus.Medium -> BlockColors.Yellow
    RadarStatus.Reached -> BlockColors.Green
}

/**
 * Zeichnet das Netzdiagramm.
 *
 * @param shares Anteil je Nährstoff (1 = 100 %)
 * @param motion true, wenn Bewegung erlaubt ist
 * @param selected aktuell gewählter Eintrag
 * @param onSelect wird mit der Auswahl aufgerufen
 */
@Composable
private fun Radar(shares: Map<Nutrient, Double>, motion: Boolean, selected: Nutrient?, onSelect: (Nutrient) -> Unit) {
    val axes = Nutrient.entries
    val reach = axes.map { n ->
        animateFloatAsState(radarReach(shares.getValue(n)), if (motion) tween(420) else snap(), label = n.name)
    }
    val accent = BlockColors.Cyan
    androidx.compose.foundation.layout.BoxWithConstraints(Modifier.fillMaxWidth()) {
        val narrow = maxWidth < 420.dp
        Layout(
            content = {
                Canvas(Modifier) {
                    val r = size.width / 2
                    /**
                     * Punkt auf der Achse [i].
                     *
                     * @param i laufende Nummer
                     * @param share Anteil
                     * @return Koordinaten
                     */
                    fun point(i: Int, share: Float): Offset {
                        val (x, y) = radarDirection(i, axes.size)
                        return Offset(r + x * r * share, r + y * r * share)
                    }
                    /**
                     * Vieleck mit einer Ecke je Achse.
                     *
                     * @param share Anteil
                     * @return Pfad
                     */
                    fun polygon(share: (Int) -> Float) = Path().apply {
                        axes.indices.forEach { i -> point(i, share(i)).let { if (i == 0) moveTo(it.x, it.y) else lineTo(it.x, it.y) } }
                        close()
                    }
                    axes.indices.forEach { drawLine(Ink.Hairline, Offset(r, r), point(it, 1f), 1.dp.toPx()) }
                    RADAR_RINGS.forEach { ring ->
                        val goal = ring == 1.0
                        drawPath(polygon { radarReach(ring) }, if (goal) Ink.Secondary else Ink.Hairline, style = Stroke((if (goal) 1.5.dp else 1.dp).toPx()))
                    }
                    val area = polygon { reach[it].value }
                    drawPath(area, accent.copy(alpha = 0.3f))
                    drawPath(area, accent, style = Stroke(2.dp.toPx()))
                }
                axes.forEach { n ->
                    val percent = radarPercent(shares.getValue(n))
                    Column(
                        Modifier.clickable(role = Role.Button, onClickLabel = "${n.title} anzeigen") { onSelect(n) }.heightIn(min = 40.dp).padding(horizontal = 2.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.Center,
                    ) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).background(statusColor(percent)))
                            Spacer(Modifier.width(4.dp))
                            Text(radarLabel(n.title, narrow), style = Type.RowHint.copy(fontSize = 11.sp), color = if (n == selected) Ink.Primary else Ink.Secondary, maxLines = 1)
                        }
                        Text("$percent %", style = Type.Clock.copy(fontSize = 10.sp), color = if (n == selected) Ink.Primary else Ink.Tertiary, maxLines = 1)
                    }
                }
            },
        ) { measurables, constraints ->
            val labels = measurables.drop(1).map { it.measure(Constraints()) }
            val gap = 6.dp.toPx()
            val r = radarRadius(constraints.maxWidth.toFloat(), labels.map { it.width.toFloat() }, gap, 120.dp.toPx())
            val labelHeight = labels.maxOf { it.height }
            val side = (2 * r).roundToInt()
            val canvas = measurables.first().measure(Constraints.fixed(side, side))
            val height = (2 * (r + gap) + 2 * labelHeight).roundToInt()
            layout(constraints.maxWidth, height) {
                val cx = constraints.maxWidth / 2f
                val cy = height / 2f
                canvas.place((cx - r).roundToInt(), (cy - r).roundToInt())
                labels.forEachIndexed { i, p ->
                    val (x, y) = radarDirection(i, labels.size)
                    // Die Beschriftung sitzt außen an ihrer Ecke: rechts linksbündig, links rechtsbündig, oben darüber.
                    p.place((cx + x * (r + gap) - p.width * (1 - x) / 2).roundToInt(), (cy + y * (r + gap) - p.height * (1 - y) / 2).roundToInt())
                }
            }
        }
    }
}

/**
 * Balken wie bis 1.38, falls es weniger als [RADAR_MIN_AXES] Nährstoffe gibt.
 *
 * @param shares Anteil je Nährstoff (1 = 100 %)
 */
@Composable
private fun NutrientBars(shares: Map<Nutrient, Double>) {
    Nutrient.entries.forEach { n ->
        val share = shares.getValue(n)
        val low = share < NUTRIENT_LOW_SHARE
        Row(Modifier.fillMaxWidth().padding(vertical = 4.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(n.title, style = Type.RowHint, color = if (low) BlockColors.Red else Ink.Secondary, modifier = Modifier.weight(1f))
            Box(Modifier.width(96.dp).height(4.dp).background(Ink.Track)) {
                Box(Modifier.fillMaxWidth(share.coerceIn(0.0, 1.0).toFloat()).height(4.dp).background(if (low) BlockColors.Red else BlockColors.Green))
            }
            Text("${radarPercent(share)} %", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(64.dp).padding(start = 12.dp))
        }
    }
}

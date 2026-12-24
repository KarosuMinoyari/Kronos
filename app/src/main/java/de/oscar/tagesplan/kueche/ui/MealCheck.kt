/*
 * Teller, Schieber und Snack-Knopf.
 */
package de.oscar.tagesplan.kueche.ui

import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.daten.FeatureStore
import androidx.compose.foundation.Canvas
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.drawscope.Fill
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.TodoStore
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.WakeRules.REPEAT_LIMIT_MINUTES
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.logik.Dishes.dinnerOn
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealTimes.mealOpen
import java.time.LocalDateTime

/**
 * Teller (abschaltbar mit [plates]), darunter der Schieber der gerade offenen Mahlzeit (nur im Essensfenster) und der
 * Snack-Knopf (immer). [snackOnly] zeigt nur den Knopf (nachts); [snackList] listet die Snacks von heute (Heute-Tab).
 *
 * @param ui Zustand der Eingabe
 * @param now aktueller Zeitpunkt
 * @param plan Blöcke des Tagesplans
 * @param motion true, wenn Bewegung erlaubt ist
 * @param plates true = Teller anzeigen
 * @param snackOnly true = nur Snack-Knopf
 * @param snackList true = heutige Snacks auflisten
 */
@Composable
fun MealCheck(ui: MealUi, now: LocalDateTime, plan: List<PlanBlock>, motion: Boolean, plates: Boolean = true, snackOnly: Boolean = false, snackList: Boolean = false) {
    val context = LocalContext.current
    if (!remember(now) { KitchenStore(context).kitchenOn }) return
    // Funktion „Snacks“ aus: kein Knopf, keine Liste; eingetragene Snacks zählen weiter.
    val snacks = remember(now) { FeatureStore(context).isOn(Feature.Snacks) }
    if (snackOnly && !snacks) return
    val store = remember { MealStore(context) }
    val kitchen = remember { KitchenStore(context) }
    val day = now.toLocalDate()
    // Hinweis, wenn die Kamera-Erlaubnis für das Frühstücksfoto fehlt
    var photoHint by remember { mutableStateOf<String?>(null) }
    val done = remember(now, ui.version) { Meal.entries.filter { store.done(it, day) }.toSet() }
    val open = remember(now, ui.version, plan, snackOnly) {
        if (snackOnly) return@remember emptyList<Meal>()
        val todos = TodoStore(context).load()
        val alarm = AlarmStore(context)
        // Solange der Wecker wiederholt, bleibt der Frühstücks-Knopf auch nach dem Fenster aktiv.
        val ringing = alarm.wakeActive && alarm.morning?.let { it.toLocalDate() == day && now.isBefore(it.plusMinutes(REPEAT_LIMIT_MINUTES)) } == true
        Meal.entries.filter { m ->
            mealOpen(plan, m, todos.firstOrNull { it.id == m.todoId }?.time, now.toLocalTime()) || (m == Meal.Breakfast && ringing && m !in done)
        }
    }
    Column(Modifier.fillMaxWidth()) {
        if (plates) MealPlates(ui, now)
        open.forEach { m ->
            if (m in done) TextAction("${m.title} zurücknehmen", Ink.Tertiary) { store.undo(m); ui.changed() }
            else {
                Spacer(Modifier.height(12.dp))
                Label("${m.title} abhaken", color = Ink.Secondary)
                Spacer(Modifier.height(6.dp))
                MealSlider(m.title, motion) { away ->
                    ui.openMeal(m, away, if (m == Meal.Dinner) dinnerOn(kitchen.dinner, kitchen.dishes, day) else null)
                }
                if (m == Meal.Breakfast) {
                    // Foto statt Eintragen: stellt auch den wiederholten Morgenwecker ab.
                    TextAction("Foto vom Frühstück", BlockColors.Green) {
                        if (hasCameraPermission(context)) { photoHint = null; ui.openPhoto() }
                        else photoHint = "Kamera-Erlaubnis fehlt: Optionen → Küche → Kamera für Fotos."
                    }
                    photoHint?.let { Text(it, style = Type.RowHint, color = BlockColors.Red) }
                }
            }
        }
        // Snack: immer da, auch außerhalb des Essensfensters.
        if (!snacks) return@Column
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.End) {
            Box(
                Modifier.size(60.dp).border(1.5.dp, BlockColors.Yellow, CircleShape).clip(CircleShape)
                    .clickable(role = Role.Button, onClickLabel = "Snack eintragen") { ui.openSnack() }
                    .semantics { contentDescription = "Snack eintragen" },
                contentAlignment = Alignment.Center,
            ) { Text("+", style = Type.NextTitle, color = BlockColors.Yellow) }
        }
        if (snackList) {
            val today = remember(now, ui.version) { store.snacks.filter { it.day == day }.sortedBy { it.time } }
            today.forEach { s ->
                Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).clickable(onClickLabel = "Snack ändern") { ui.openSnack(s) }, verticalAlignment = Alignment.CenterVertically) {
                    Label("Snack" + (s.time?.let { " · " + formatClock(it) } ?: ""), color = Ink.Secondary)
                    Spacer(Modifier.weight(1f))
                    Text("${s.kcal} kcal · ${formatEuro(s.cents)}" + if (s.edited) " · bearbeitet" else "", style = Type.RowHint, color = Ink.Secondary)
                }
            }
        }
    }
}

/**
 * Die drei Teller ohne Beschriftung (Früh, Mittag, Abend von links), leuchtend wenn abgehakt.
 *
 * @param ui Zustand der Eingabe
 * @param now aktueller Zeitpunkt
 * @param size Kantenlänge
 */
@Composable
fun MealPlates(ui: MealUi, now: LocalDateTime, size: Dp = 30.dp) {
    val context = LocalContext.current
    if (!remember(now) { KitchenStore(context).kitchenOn }) return
    val store = remember { MealStore(context) }
    val done = remember(now, ui.version) { Meal.entries.filter { store.done(it, now.toLocalDate()) }.toSet() }
    Row(horizontalArrangement = Arrangement.spacedBy(size / 2)) {
        Meal.entries.forEach { m ->
            Plate(m in done, size, Modifier.semantics { contentDescription = m.title + if (m in done) " abgehakt" else " offen" })
        }
    }
}

/**
 * Zeichnet einen Teller.
 *
 * @param lit true = leuchtet
 * @param diameter Durchmesser
 * @param modifier Compose-Modifier
 */
@Composable
private fun Plate(lit: Boolean, diameter: Dp, modifier: Modifier) {
    Canvas(modifier.size(diameter)) {
        val r = size.minDimension / 2
        val color = if (lit) BlockColors.Yellow else Ink.Tertiary
        if (lit) drawCircle(color.copy(alpha = 0.22f), r * 1.25f)
        drawCircle(color, r, style = Stroke(2.dp.toPx()))
        drawCircle(color, r * 0.55f, style = if (lit) Fill else Stroke(1.dp.toPx()))
    }
}

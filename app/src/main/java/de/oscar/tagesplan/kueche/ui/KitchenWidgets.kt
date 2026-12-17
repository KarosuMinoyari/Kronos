/*
 * Kleine Bausteine des Küche-Tabs.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.logik.MealRecord
import de.oscar.tagesplan.kueche.logik.SnackBudget.snackKcal

/** Kurzer Name der Mahlzeit */
internal val Meal.todoLabel get() = if (this == Meal.Breakfast) "Früh" else if (this == Meal.Lunch) "Mittag" else "Abend"

/**
 * Heute gegessene Kalorien gegen das Tagesziel; neuer Tag = null.
 *
 * @param today heutiges Datum
 * @param snackKcal Kalorien der Snacks
 * @param goal Tagesziel
 */
@Composable
internal fun KcalBar(today: List<MealRecord>, snackKcal: Int, goal: Int) {
    val eaten = today.sumOf { it.kcal ?: 0 } + snackKcal
    val unknown = today.count { it.kcal == null }
    Spacer(Modifier.height(16.dp))
    Row {
        Label("Kalorien heute")
        Spacer(Modifier.weight(1f))
        Text("$eaten / $goal kcal", style = Type.Clock, color = Ink.Primary)
    }
    Spacer(Modifier.height(8.dp))
    Box(Modifier.fillMaxWidth().height(8.dp).background(Ink.Track)) {
        Box(Modifier.fillMaxWidth((eaten.toFloat() / goal).coerceIn(0f, 1f)).height(8.dp).background(if (eaten > goal) BlockColors.Orange else BlockColors.Green))
    }
    if (unknown > 0) Text("$unknown Mahlzeiten ohne Kalorienangabe", style = Type.RowHint, color = Ink.Tertiary)
}

/**
 * Runder Knopf (Linie in [color]); [text] null = Kamera-Symbol.
 *
 * @param text Text, null = keiner
 * @param description Beschreibung für Bedienungshilfen
 * @param color Farbe
 * @param modifier Compose-Modifier
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
internal fun RoundButton(text: String?, description: String, color: androidx.compose.ui.graphics.Color, modifier: Modifier, onClick: () -> Unit) {
    Box(
        modifier.size(60.dp).background(Ink.Background, CircleShape).border(1.5.dp, color, CircleShape).clip(CircleShape)
            .clickable(role = Role.Button, onClick = onClick).semantics { contentDescription = description },
        contentAlignment = Alignment.Center,
    ) {
        if (text != null) Text(text, style = Type.NextTitle, color = color)
        else androidx.compose.foundation.Canvas(Modifier.size(26.dp)) {
            val s = size.minDimension
            val w = 2.dp.toPx()
            drawRoundRect(color, androidx.compose.ui.geometry.Offset(0f, s * 0.24f), androidx.compose.ui.geometry.Size(s, s * 0.66f), androidx.compose.ui.geometry.CornerRadius(3.dp.toPx()), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawCircle(color, s * 0.2f, androidx.compose.ui.geometry.Offset(s / 2, s * 0.57f), style = androidx.compose.ui.graphics.drawscope.Stroke(w))
            drawRect(color, androidx.compose.ui.geometry.Offset(s * 0.3f, s * 0.1f), androidx.compose.ui.geometry.Size(s * 0.4f, s * 0.14f))
        }
    }
}

/**
 * Überschrift eines Abschnitts mit Wert rechts.
 *
 * @param title Titel
 * @param right Wert rechts
 * @param modifier Compose-Modifier
 */
@Composable
internal fun Header(title: String, right: String, modifier: Modifier = Modifier) {
    Column(modifier) {
        Spacer(Modifier.height(40.dp))
        Row {
            Label(title)
            Spacer(Modifier.weight(1f))
            Label(right)
        }
        Spacer(Modifier.height(12.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/**
 * Zeile mit eckigem Kästchen ([checked] null = keins), Titel und Hinweis.
 *
 * @param title Titel
 * @param hint kurzer Hinweistext
 * @param checked Häkchen, null = kein Kästchen
 * @param hintColor Farbe des Hinweises
 * @param action Text der Aktion, null = keine
 * @param below zusätzlicher Inhalt unter der Zeile
 * @param mark Marke am Rand
 * @param onCheck wird beim Häkchen aufgerufen
 */
@Composable
internal fun CheckRow(
    title: String,
    hint: String?,
    checked: Boolean? = false,
    hintColor: androidx.compose.ui.graphics.Color = Ink.Tertiary,
    action: Pair<String, () -> Unit>? = null,
    below: (@Composable () -> Unit)? = null,
    mark: Boolean = false,
    onCheck: () -> Unit,
) {
    Column(Modifier.clickable(role = Role.Button, onClick = onCheck)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 60.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            if (checked != null) {
                val box = Modifier.size(18.dp)
                val shape = RoundedCornerShape(3.dp)
                Box(if (checked) box.background(BlockColors.Coral, shape) else box.border(1.5.dp, Ink.Tertiary, shape))
                Spacer(Modifier.width(18.dp))
            }
            if (mark) {
                Box(Modifier.size(8.dp).background(BlockColors.Red))
                Spacer(Modifier.width(10.dp))
            }
            Column(Modifier.weight(1f)) {
                Text(title, style = Type.RowTitle, color = Ink.Primary)
                hint?.let { Text(it, style = Type.RowHint, color = hintColor) }
            }
            action?.let { (label, onClick) -> TextAction(label, Ink.Secondary, onClick) }
        }
        below?.invoke()
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/**
 * Füllstand einer Standardsache gegenüber der Mindestmenge.
 *
 * @param share Anteil
 * @param low true = unter der Mindestmenge
 */
@Composable
internal fun StockBar(share: Float, low: Boolean) {
    Box(Modifier.fillMaxWidth().padding(bottom = 10.dp).height(3.dp).background(Ink.Track)) {
        Box(Modifier.fillMaxWidth(share).height(3.dp).background(if (low) BlockColors.Red else BlockColors.Green))
    }
}

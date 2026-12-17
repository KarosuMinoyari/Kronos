/*
 * Preisabfrage und Essenskosten je Monat.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.Ingredients.formatIngredient
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.MonthCost
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Monat mit Jahr */
private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)

/**
 * Nach dem Abhaken eines Einkaufs: Preis optional eintragen.
 *
 * @param item Zutat
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 * @param onSkip wird beim Überspringen aufgerufen
 */
@Composable
internal fun PriceAsk(item: Ingredient, onSave: (Int) -> Unit, onSkip: () -> Unit) {
    // Preis-Eingabe
    var text by remember(item) { mutableStateOf("") }
    Column(Modifier.padding(top = 14.dp)) {
        Field("Preis für ${formatIngredient(item)} (optional)", text, { text = it }, KeyboardType.Decimal, mono = true)
        Row {
            TextAction("Speichern", BlockColors.Green) { parseCents(text)?.let(onSave) }
            Spacer(Modifier.width(24.dp))
            TextAction("Überspringen", Ink.Secondary, onSkip)
        }
    }
}

/**
 * Essensausgaben je Monat: auswärts und selbst gekocht als zweigeteilter Balken (Länge relativ zum teuersten Monat).
 *
 * @param months Monatssummen
 */
@Composable
internal fun CostOverview(months: List<MonthCost>) {
    if (months.isEmpty()) {
        Text("Noch keine Mahlzeiten. Unter Heute abhaken.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 14.dp))
        return
    }
    val max = months.maxOf { it.total }.coerceAtLeast(1)
    Column {
        months.take(6).forEach { m ->
            Column(Modifier.padding(top = 14.dp)) {
                Row {
                    Text(m.month.format(MONTH), style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
                    Text(formatEuro(m.total), style = Type.Clock, color = Ink.Primary)
                }
                Row(Modifier.fillMaxWidth().padding(vertical = 6.dp).height(8.dp).background(Ink.Track), verticalAlignment = Alignment.CenterVertically) {
                    listOf(m.away to BlockColors.Orange, m.cooked to BlockColors.Green, m.snacks to BlockColors.Yellow, (max - m.total) to Ink.Track).forEach { (v, c) ->
                        if (v > 0) Box(Modifier.weight(v.toFloat()).height(8.dp).background(c))
                    }
                }
                Text("auswärts ${formatEuro(m.away)} · gekocht ${formatEuro(m.cooked)} · Snacks ${formatEuro(m.snacks)}", style = Type.RowHint, color = Ink.Secondary)
                if (m.incomplete > 0) Text("${m.incomplete} Mahlzeiten ohne vollständigen Preis", style = Type.RowHint, color = Ink.Tertiary)
            }
        }
    }
}

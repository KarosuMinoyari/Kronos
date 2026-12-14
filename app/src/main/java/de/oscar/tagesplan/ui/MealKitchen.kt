package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.MonthCost
import de.oscar.tagesplan.logic.ReceiptLine
import de.oscar.tagesplan.logic.formatEuro
import de.oscar.tagesplan.logic.formatIngredient
import de.oscar.tagesplan.logic.parseCents
import de.oscar.tagesplan.logic.parseReceipt
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Nach dem Abhaken eines Einkaufs: Preis optional eintragen. */
@Composable
internal fun PriceAsk(item: Ingredient, onSave: (Int) -> Unit, onSkip: () -> Unit) {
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
 * Kassenbon von Hand: eine Zeile je Posten, Vorschau zum Prüfen, erst „Übernehmen“ schreibt in Vorrat und Preisliste.
 * Keine Texterkennung: ML Kit sendet laut Google Nutzungsdaten ins Netz (gegen die Lokal-Regel).
 */
@Composable
internal fun ReceiptEntry(onApply: (List<ReceiptLine>) -> Unit) {
    var open by remember { mutableStateOf(false) }
    var text by remember { mutableStateOf("") }
    if (!open) {
        TextAction("Kassenbon eintragen", Ink.Secondary) { open = true }
        return
    }
    val lines = parseReceipt(text)
    Column {
        Label("Eine Zeile je Posten, z. B. „500 g Nudeln 1,29“")
        BasicTextField(
            value = text,
            onValueChange = { text = it },
            textStyle = Type.RowTitle.copy(color = Ink.Primary),
            cursorBrush = SolidColor(Ink.Primary),
            modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(vertical = 8.dp),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Track))
        lines.forEach {
            Row(Modifier.fillMaxWidth().padding(top = 8.dp)) {
                Text(formatIngredient(it.item), style = Type.RowHint, color = Ink.Primary, modifier = Modifier.weight(1f))
                Text(it.cents?.let(::formatEuro) ?: "ohne Preis", style = Type.Clock, color = Ink.Secondary)
            }
        }
        Row {
            TextAction(if (lines.isEmpty()) "Übernehmen" else "${lines.size} übernehmen", if (lines.isEmpty()) Ink.Tertiary else BlockColors.Green) {
                if (lines.isNotEmpty()) {
                    onApply(lines)
                    text = ""
                    open = false
                }
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary) { open = false }
        }
    }
}

private val MONTH = DateTimeFormatter.ofPattern("MMMM yyyy", Locale.GERMAN)

/** Essensausgaben je Monat: auswärts und selbst gekocht als zweigeteilter Balken (Länge relativ zum teuersten Monat). */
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
                    listOf(m.away to BlockColors.Orange, m.cooked to BlockColors.Green, (max - m.total) to Ink.Track).forEach { (v, c) ->
                        if (v > 0) Box(Modifier.weight(v.toFloat()).height(8.dp).background(c))
                    }
                }
                Text("auswärts ${formatEuro(m.away)} · gekocht ${formatEuro(m.cooked)}", style = Type.RowHint, color = Ink.Secondary)
                if (m.incomplete > 0) Text("${m.incomplete} Mahlzeiten ohne vollständigen Preis", style = Type.RowHint, color = Ink.Tertiary)
            }
        }
    }
}

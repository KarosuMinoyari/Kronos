/*
 * Nährwert-Suche zu einem Gericht.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.OnlineFacts
import de.oscar.tagesplan.kueche.logik.Facts
import de.oscar.tagesplan.kueche.logik.Ingredients.formatAmount
import de.oscar.tagesplan.kueche.logik.OffHit
import de.oscar.tagesplan.kueche.logik.OffResults.eatenGrams
import de.oscar.tagesplan.kueche.logik.OffResults.scaleFacts
import kotlinx.coroutines.launch

/**
 * Name eines Auswärts-Gerichts mit „Nährwerte suchen“: Treffer antippen, Menge eingeben, [onApply] bekommt die
 * umgerechneten Werte und die Gramm. Netz nur auf den Knopf.
 *
 * @param name Name
 * @param onName wird bei Änderung des Namens aufgerufen
 * @param onSearched wird beim Start einer Suche aufgerufen
 * @param onApply wird mit den Werten und den Gramm aufgerufen
 */
@Composable
internal fun NutritionSearch(name: String, onName: (String) -> Unit, onSearched: () -> Unit = {}, onApply: (Facts, Double) -> Unit) {
    val scope = rememberCoroutineScope()
    // true = Suche läuft
    var busy by remember { mutableStateOf(false) }
    // Gefundene Produkte
    var hits by remember(name) { mutableStateOf(emptyList<OffHit>()) }
    // Fehler oder „nichts gefunden“
    var message by remember(name) { mutableStateOf<String?>(null) }
    // Gewählter Treffer
    var chosen by remember(name) { mutableStateOf<OffHit?>(null) }
    // true = Menge in Portionen, sonst Gramm
    var portions by remember(name) { mutableStateOf(false) }
    // Eingabe Menge
    var amount by remember(name) { mutableStateOf("") }

    Row(verticalAlignment = Alignment.CenterVertically) {
        Column(Modifier.weight(1f)) { Field("Name des Gerichts", name, { onName(it.take(60)) }) }
        Spacer(Modifier.width(12.dp))
        TextAction(if (busy) "Sucht …" else "Nährwerte suchen", if (name.isBlank()) Ink.Tertiary else BlockColors.Cyan) {
            if (busy || name.isBlank()) return@TextAction
            busy = true
            message = null
            chosen = null
            onSearched()
            scope.launch {
                val found = OnlineFacts.search(name)
                hits = found.orEmpty()
                message = when {
                    found == null -> "Keine Verbindung zu Open Food Facts. Werte bitte von Hand eintragen."
                    found.isEmpty() -> "Kein Treffer. Werte bitte von Hand eintragen."
                    else -> null
                }
                busy = false
            }
        }
    }
    message?.let { Text(it, style = Type.RowHint, color = BlockColors.Orange) }
    val hit = chosen
    if (hit == null) {
        hits.forEach { h ->
            Column(
                Modifier.fillMaxWidth().heightIn(min = 52.dp).clickable(role = Role.Button) {
                    chosen = h
                    portions = h.servingGrams != null
                    amount = if (h.servingGrams != null) "1" else ""
                }.padding(vertical = 6.dp),
            ) {
                Text(listOf(h.name, h.brand).filter { it.isNotEmpty() }.joinToString(" · "), style = Type.RowTitle, color = Ink.Primary)
                val portion = h.servingGrams?.let { g -> "Portion ${formatAmount(g)} g: ${Math.round(scaleFacts(h.per100, g).kcal!!)} kcal · " }.orEmpty()
                Text("$portion${Math.round(h.per100.kcal!!)} kcal je 100 g", style = Type.RowHint, color = Ink.Tertiary)
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        }
    } else {
        Text(hit.name, style = Type.RowTitle, color = Ink.Primary)
        if (hit.servingGrams != null) {
            SortChips(listOf(true, false), portions, { if (it) "Portionen (${formatAmount(hit.servingGrams)} g)" else "Gramm" }, title = "Menge in") {
                portions = it
                amount = if (it) "1" else ""
            }
        }
        Field(if (portions) "Portionen gegessen" else "Gramm gegessen", amount, { amount = it.take(6) }, KeyboardType.Decimal, mono = true)
        val grams = eatenGrams(amount, portions, hit.servingGrams)
        val facts = grams?.let { scaleFacts(hit.per100, it) }
        facts?.let { Text("= ${formatAmount(grams)} g · ${Math.round(it.kcal!!)} kcal", style = Type.RowHint, color = Ink.Secondary) }
        Row {
            TextAction("Übernehmen", if (facts == null) Ink.Tertiary else BlockColors.Green) {
                if (facts != null && grams != null) {
                    onApply(facts, grams)
                    hits = emptyList()
                    chosen = null
                }
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Zurück", Ink.Secondary) { chosen = null }
        }
    }
}

/*
 * Optionen → Küche: gemerkte Bon-Namen ansehen, ergänzen und entfernen.
 */
package de.oscar.tagesplan.einstellungen.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.logik.ProductNames.nameKey

/**
 * Liste der gemerkten Bon-Namen („Denner Poulet“ → „Hühnerbrust“): eigene Regeln anlegen und entfernen. Dieselben Regeln
 * lernt die App beim Bestätigen einer Karteikarte; sie gelten auch für ähnlich geschriebene Namen.
 */
@Composable
internal fun ReceiptNamesSettings() {
    val context = LocalContext.current
    val store = remember { KitchenStore(context) }
    // gemerkte Namen (Bon-Schlüssel → Zutat)
    var names by remember { mutableStateOf(store.receiptNames) }
    // Eingabe: Name auf dem Bon
    var raw by remember { mutableStateOf("") }
    // Eingabe: gewünschte Zutat
    var wanted by remember { mutableStateOf("") }

    Label("Namen vom Kassenbon")
    Text(
        "Was die App beim Bon-Foto aus einem Namen machen soll. Gemerkt wird automatisch, wenn du eine Karte änderst und übernimmst.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp),
    )
    names.entries.sortedBy { it.key }.forEach { (key, value) ->
        Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(key, style = Type.RowHint, color = Ink.Tertiary)
                Text(value, style = Type.RowTitle, color = Ink.Primary)
            }
            TextAction("Entfernen", BlockColors.Red) {
                names = names - key
                store.receiptNames = names
            }
        }
    }
    Spacer(Modifier.height(8.dp))
    Field("Name auf dem Bon (z. B. Denner Poulet)", raw, { raw = it })
    Spacer(Modifier.height(8.dp))
    Field("Wird zu (z. B. Hühnerbrust)", wanted, { wanted = it })
    TextAction("Hinzufügen", BlockColors.Green) {
        val key = nameKey(raw)
        if (key.isNotEmpty() && wanted.isNotBlank()) {
            names = names + (key to wanted.trim())
            store.receiptNames = names
            raw = ""; wanted = ""
        }
    }
}

package de.oscar.tagesplan.ui

import de.oscar.tagesplan.logic.Currency
import de.oscar.tagesplan.logic.formatCents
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
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.data.MealStore
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.formatAmount
import de.oscar.tagesplan.logic.formatEuro
import de.oscar.tagesplan.logic.mealCost
import de.oscar.tagesplan.logic.parseCents
import de.oscar.tagesplan.logic.priceAmount
import de.oscar.tagesplan.logic.priceLabel
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type

private fun decimal(s: String) = s.filter { it.isDigit() || it == ',' || it == '.' }.take(8)

/**
 * Optionen → Küche: alle Zutaten des Vorrats mit Mindestmenge und Preis, direkt änderbar (gespeichert wird bei jeder
 * gültigen Eingabe). Eine Mindestmenge macht die Zutat zur Standardsache (Einkaufsliste und Hinweis, wenn sie knapp wird).
 */
@Composable
internal fun IngredientTable() {
    val context = LocalContext.current
    val kitchen = remember { KitchenStore(context) }
    val meals = remember { MealStore(context) }
    var pantry by remember { mutableStateOf(kitchen.pantry) }
    val prices = remember { meals.prices }
    if (pantry.isEmpty()) {
        Text("Der Vorrat ist leer. Zutaten legst du unter Küche → Vorrat an.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp))
        return
    }
    pantry.forEachIndexed { i, item ->
        // Der Text liegt hier, nicht im Vorrat: halbfertige Eingaben („1,“) dürfen stehen bleiben.
        var minimum by remember(item.name) { mutableStateOf(item.minimum?.let(::formatAmount).orEmpty()) }
        var price by remember(item.name) {
            mutableStateOf(mealCost(listOf(Ingredient(item.name, priceAmount(item.unit), item.unit)), prices).cents?.let { formatCents(it) }.orEmpty())
        }
        Column(Modifier.fillMaxWidth().padding(top = 14.dp)) {
            Text(item.name + if (item.unit.isNotEmpty()) " (${item.unit})" else "", style = Type.RowTitle, color = Ink.Primary)
            Row(Modifier.fillMaxWidth()) {
                Column(Modifier.weight(1f).padding(end = 12.dp)) {
                    Field("Mindestmenge", minimum, { t ->
                        minimum = decimal(t)
                        val m = minimum.replace(',', '.').toDoubleOrNull()
                        if (minimum.isBlank() || m != null) {
                            val changed = item.copy(minimum = m, staple = item.staple || m != null)
                            pantry = pantry.toMutableList().also { it[i] = changed }
                            kitchen.pantry = pantry
                        }
                    }, KeyboardType.Decimal, mono = true)
                }
                Column(Modifier.weight(1f)) {
                    Field(priceLabel(item.unit) + " (${Currency.symbol})", price, { t ->
                        price = decimal(t)
                        parseCents(price)?.let { meals.setPrice(Ingredient(item.name, priceAmount(item.unit), item.unit), it) }
                    }, KeyboardType.Decimal, mono = true)
                }
            }
        }
    }
    Spacer(Modifier.height(8.dp))
}

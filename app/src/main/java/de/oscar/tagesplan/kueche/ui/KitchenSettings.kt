/*
 * Einstellungen der Küche.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.logik.Currency
import de.oscar.tagesplan.kueche.logik.Ingredients.formatAmount
import de.oscar.tagesplan.kueche.logik.Nutrient

/**
 * Optionen → Küche: Schwelle der Einkaufsliste und tägliche Erinnerung.
 *
 * @return true, wenn die Benachrichtigungs-Erlaubnis fehlt
 */
@Composable
internal fun KitchenSettings(): Boolean {
    val context = LocalContext.current
    val store = remember { KitchenStore(context) }
    var kitchenOn by remember { mutableStateOf(store.kitchenOn) }
    var threshold by remember { mutableStateOf(store.threshold) }
    var reminderOn by remember { mutableStateOf(store.reminderOn) }
    var reminderAt by remember { mutableStateOf(store.reminderAt) }
    var editingTime by remember { mutableStateOf(false) }
    SettingRow(
        label = "Küche",
        hint = "Aus: kein Küche-Tab, keine Teller, Schieber und Snack-Knöpfe, keine Erinnerungen, Recap oder Budget-Warnung. Alle Daten bleiben erhalten.",
        value = if (kitchenOn) "AN" else "AUS",
        valueColor = if (kitchenOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(kitchenOn, role = Role.Switch) { on ->
            kitchenOn = on
            store.kitchenOn = on
            KitchenReminder.sync(context)
        },
    )
    if (!kitchenOn) return false
    var currency by remember { mutableStateOf(Currency.symbol) }
    SortChips(Currency.options, currency, { it }, title = "Währung") {
        currency = it
        Currency.symbol = it
        store.currency = it
    }
    SettingRow(
        label = "Vorrat für mindestens",
        hint = "Weniger kochbereite Rezepte → die fehlenden Zutaten der nächstbesten Rezepte kommen auf die Einkaufsliste.",
        value = "$threshold REZEPTE",
        valueColor = Ink.Secondary,
    )
    Row {
        TextAction("− Weniger", Ink.Secondary) { threshold = (threshold - 1).coerceAtLeast(0); store.threshold = threshold }
        Spacer(Modifier.width(28.dp))
        TextAction("+ Mehr", Ink.Secondary) { threshold = (threshold + 1).coerceAtMost(9); store.threshold = threshold }
    }
    var nutritionOn by remember { mutableStateOf(store.nutritionOn) }
    var refs by remember { mutableStateOf(store.nutrientRefs) }
    var editingRefs by remember { mutableStateOf(false) }
    SettingRow(
        label = "Nährwerte",
        hint = "Netzdiagramm der Woche in der Küchen-Übersicht und im Recap. Grobe Richtwerte, keine Ernährungsberatung.",
        value = if (nutritionOn) "AN" else "AUS",
        valueColor = if (nutritionOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(nutritionOn, role = Role.Switch) { on -> nutritionOn = on; store.nutritionOn = on },
    )
    if (nutritionOn) {
        if (editingRefs) {
            val texts = remember { mutableStateOf(Nutrient.entries.associateWith { formatAmount(refs.getValue(it)) }) }
            Spacer(Modifier.height(12.dp))
            Nutrient.entries.forEach { n ->
                Field("${n.title} pro Tag (${n.unit})", texts.value.getValue(n), { v -> texts.value = texts.value + (n to v.filter { it.isDigit() || it == ',' || it == '.' }.take(7)) }, KeyboardType.Decimal, mono = true)
            }
            Row {
                TextAction("Übernehmen", BlockColors.Green) {
                    refs = Nutrient.entries.associateWith { n -> texts.value.getValue(n).replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: refs.getValue(n) }
                    store.nutrientRefs = refs
                    editingRefs = false
                }
                Spacer(Modifier.width(24.dp))
                TextAction("Standardwerte", Ink.Secondary) {
                    refs = Nutrient.entries.associateWith { it.dailyDefault }
                    store.nutrientRefs = refs
                    editingRefs = false
                }
            }
        } else {
            SettingRow(
                "Richtwerte pro Tag",
                "ÄNDERN",
                Ink.Secondary,
                Modifier.clickable { editingRefs = true },
                hint = Nutrient.entries.joinToString(" · ") { "${it.short} ${formatAmount(refs.getValue(it))} ${it.unit}" },
            )
        }
    }
    var lowAlert by remember { mutableStateOf(store.lowAlertOn) }
    SettingRow(
        label = "Hinweis bei knappen Standardsachen",
        hint = "Benachrichtigung, sobald eine Standardsache unter ihre Mindestmenge fällt. Auf der Einkaufsliste und im Tagesplan steht sie trotzdem.",
        value = if (lowAlert) "AN" else "AUS",
        valueColor = if (lowAlert) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(lowAlert, role = Role.Switch) { on -> lowAlert = on; store.lowAlertOn = on },
    )
    SettingRow(
        label = "Erinnerung",
        hint = "Ruhige Benachrichtigung mit der Einkaufsliste, nur wenn etwas draufsteht.",
        value = if (reminderOn) "AN" else "AUS",
        valueColor = if (reminderOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(reminderOn, role = Role.Switch) { on ->
            reminderOn = on
            store.reminderOn = on
            KitchenReminder.sync(context)
        },
    )
    if (editingTime) {
        var text by remember { mutableStateOf(formatClock(reminderAt)) }
        var error by remember { mutableStateOf(false) }
        Spacer(Modifier.height(12.dp))
        Field("Uhrzeit der Erinnerung", text, { text = it }, KeyboardType.Number, mono = true)
        if (error) Text("Uhrzeit als HH:MM eingeben.", style = Type.RowHint, color = BlockColors.Red)
        TextAction("Übernehmen", BlockColors.Green) {
            val t = parseClock(text)
            error = t == null
            if (t != null) {
                reminderAt = t
                store.reminderAt = t
                KitchenReminder.sync(context)
                editingTime = false
            }
        }
    } else {
        SettingRow("Uhrzeit der Erinnerung", formatClock(reminderAt), Ink.Primary, Modifier.clickable { editingTime = true })
    }
    return true
}

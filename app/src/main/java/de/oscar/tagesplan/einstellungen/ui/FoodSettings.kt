/*
 * Optionen → Küche.
 */
package de.oscar.tagesplan.einstellungen.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import de.oscar.tagesplan.alarm.EveningReminder
import de.oscar.tagesplan.alarm.RecapReminder
import de.oscar.tagesplan.global.daten.DefaultTodos
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import de.oscar.tagesplan.global.logik.WakeRules.SNOOZE_MINUTES
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.logik.Currency
import de.oscar.tagesplan.kueche.logik.MealCosts.formatCents
import de.oscar.tagesplan.kueche.logik.MealCosts.monthCosts
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.MealTimes.mealWindow
import de.oscar.tagesplan.kueche.ui.CostOverview
import de.oscar.tagesplan.kueche.ui.IngredientTable
import de.oscar.tagesplan.kueche.ui.hasCameraPermission
import de.oscar.tagesplan.quests.ui.TodoEditor

/**
 * Optionen → Küche, der Teil rund ums Essen, der seit 1.38.0 hier gebündelt ist: Essenszeiten (Name, Uhrzeit, Punkte
 * der Mahlzeiten), Frage zur Abend-Wahl, Kalorienziel, Durchschnitte, Recap-Zeit und die Essenskosten. Gespeichert wird wie bisher.
 *
 * @param todos Einträge der To-do-Liste
 * @param onTodosChange wird mit der geänderten To-do-Liste aufgerufen
 */
@Composable
internal fun FoodSettings(todos: List<TodoItem>, onTodosChange: (List<TodoItem>) -> Unit) {
    val context = LocalContext.current
    var edited by remember { mutableStateOf<Meal?>(null) }
    val plan = remember { PlanStore(context).forDay() }

    Spacer(Modifier.height(32.dp))
    Label("Essenszeiten")
    Text(
        "Folgen den Essens-Blöcken des heutigen Tagesplans (30 Min davor bis 30 Min danach, Frühstück 15). In dieser Zeit sind Schieber und Teller unter Heute und auf der Karte bedienbar. Antippen: Name, Punkte und die Uhrzeit, die ohne Essens-Block gilt.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp),
    )
    Meal.entries.forEach { m ->
        val item = todos.firstOrNull { it.id == m.todoId } ?: DefaultTodos.first { it.id == m.todoId }
        if (edited == m) {
            TodoEditor(
                item,
                canDelete = false,
                onSave = { changed ->
                    onTodosChange(if (todos.any { it.id == changed.id }) todos.map { if (it.id == changed.id) changed else it } else todos + changed)
                    edited = null
                },
                onDelete = {},
                onCancel = { edited = null },
            )
        } else {
            val window = mealWindow(plan, m, item.time)
            SettingRow(
                item.name,
                window?.let { "${formatClock(it.first)}–${formatClock(it.second)}" } ?: "OHNE ZEIT",
                Ink.Secondary,
                Modifier.clickable { edited = m },
                hint = "${item.points} P",
            )
        }
    }
    SettingRow(
        "Morgenwecker",
        "ALLE $SNOOZE_MINUTES MIN",
        Ink.Secondary,
        Modifier,
        hint = "Klingelt, bis das Frühstück abgehakt ist. Ein und aus, Ton und Lautstärke unter Optionen → Wecker.",
    )

    EveningAskRow()

    Spacer(Modifier.height(32.dp))
    Label("Übersicht und Recap")
    val store = remember { KitchenStore(context) }
    var goal by remember { mutableStateOf(store.kcalGoal) }
    var days by remember { mutableStateOf(store.averageDays) }
    var recapAt by remember { mutableStateOf(store.recapAt) }
    var recapText by remember { mutableStateOf<String?>(null) }
    SettingRow("Tagesziel Kalorien", "$goal KCAL", Ink.Secondary)
    Row {
        TextAction("− Weniger", Ink.Secondary) { goal = (goal - 100).coerceAtLeast(800); store.kcalGoal = goal }
        Spacer(Modifier.width(28.dp))
        TextAction("+ Mehr", Ink.Secondary) { goal = (goal + 100).coerceAtMost(6000); store.kcalGoal = goal }
    }
    SettingRow("Durchschnitte aus", "$days TAGE", Ink.Secondary, hint = "Ø Kalorien und Preis je Mahlzeit, Ersatzwert im Recap.")
    Row {
        TextAction("− Weniger", Ink.Secondary) { days = (days - 5).coerceAtLeast(5); store.averageDays = days }
        Spacer(Modifier.width(28.dp))
        TextAction("+ Mehr", Ink.Secondary) { days = (days + 5).coerceAtMost(90); store.averageDays = days }
    }
    val text = recapText
    if (text == null) {
        SettingRow("Wochen-Recap", "SO " + formatClock(recapAt), Ink.Primary, Modifier.clickable { recapText = formatClock(recapAt) })
    } else {
        Field("Uhrzeit am Sonntag (HH:MM)", text, { recapText = it }, KeyboardType.Number, mono = true)
        TextAction("Übernehmen", BlockColors.Green) {
            parseClock(text)?.let { recapAt = it; store.recapAt = it; RecapReminder.sync(context); recapText = null }
        }
    }
    Text("Kassenbon eintragen (auch per Foto): Küche → Vorrat → Einkaufsliste.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp))

    Spacer(Modifier.height(32.dp))
    Label("Monatsbudget")
    var budgetText by remember { mutableStateOf(formatCents(store.budgetCents)) }
    var alertOn by remember { mutableStateOf(store.budgetAlertOn) }
    Field("Essensbudget pro Monat (${Currency.symbol})", budgetText, { t ->
        budgetText = t.filter { it.isDigit() || it == ',' || it == '.' }.take(7)
        parseCents(budgetText)?.let { store.budgetCents = it }
    }, KeyboardType.Decimal, mono = true)
    SettingRow(
        label = "Warnung bei 80 %",
        hint = "Einmal im Monat eine ruhige Benachrichtigung, sobald gekochte, auswärts gegessene Mahlzeiten und Snacks 80 % des Budgets erreichen. Der Zwischenstand steht im Wochen-Recap.",
        value = if (alertOn) "AN" else "AUS",
        valueColor = if (alertOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(alertOn, role = Role.Switch) { alertOn = it; store.budgetAlertOn = it },
    )

    Spacer(Modifier.height(32.dp))
    Label("Kamera")
    var camera by remember { mutableStateOf(hasCameraPermission(context)) }
    val askCamera = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { camera = it }
    SettingRow(
        label = "Kamera für Fotos",
        hint = "Nährwert-Schild und Kassenbon werden direkt in der App aufgenommen, auch auf dem Sperrbildschirm ohne Entsperren. Gelesen wird nur auf dem Handy, das Foto wird nie gespeichert. Einmal hier erlauben.",
        value = if (camera) "ERLAUBT" else "ERLAUBEN",
        valueColor = if (camera) BlockColors.Green else Ink.Secondary,
        modifier = Modifier.clickable(enabled = !camera) { askCamera.launch(android.Manifest.permission.CAMERA) },
    )

    Spacer(Modifier.height(32.dp))
    Label("Zutaten")
    var tableOpen by remember { mutableStateOf(false) }
    SettingRow(
        label = "Mindestmengen und Preise",
        hint = "Alle Zutaten des Vorrats auf einen Blick, direkt änderbar.",
        value = if (tableOpen) "ZU" else "AUF",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable { tableOpen = !tableOpen },
    )
    if (tableOpen) IngredientTable()

    Spacer(Modifier.height(32.dp))
    Label("Essenskosten pro Monat")
    CostOverview(remember { MealStore(context).let { monthCosts(it.records, it.snacks) } })
}

/** Schalter „Frage zur Abend-Wahl“; unter Optionen → Küche, bei ausgeschalteter Küche unter Tagesplan → Wochenplan. */
@Composable
internal fun EveningAskRow() {
    val context = LocalContext.current
    var ask by remember { mutableStateOf(PlanStore(context).eveningAsk) }
    SettingRow(
        label = "Frage zur Abend-Wahl",
        hint = "Benachrichtigung „Wo isst du heute?“ 30 Minuten vor „ab“ mit einem Knopf je Variante, nur an Tagen mit „abend“ im Wochenplan und nur ohne Wahl. " +
            "Gewählt wird sonst auf Heute oder der Karte; ohne Wahl gilt „standard“.",
        value = if (ask) "AN" else "AUS",
        valueColor = if (ask) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(ask, role = Role.Switch) { on ->
            ask = on
            PlanStore(context).eveningAsk = on
            EveningReminder.sync(context)
        },
    )
}

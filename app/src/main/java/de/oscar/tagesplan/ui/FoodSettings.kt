package de.oscar.tagesplan.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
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
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.EveningReminder
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.data.DefaultTodos
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.data.MealStore
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.data.TodoItem
import de.oscar.tagesplan.logic.Meal
import de.oscar.tagesplan.logic.ReceiptLine
import de.oscar.tagesplan.logic.SNOOZE_MINUTES
import de.oscar.tagesplan.logic.addToPantry
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.mealWindow
import de.oscar.tagesplan.logic.monthCosts
import de.oscar.tagesplan.logic.newlyLow
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type

/**
 * Optionen → Küche, der Teil rund ums Essen, der seit 1.38.0 hier gebündelt ist: Essenszeiten (Name, Uhrzeit, Punkte
 * der Mahlzeiten), Frage zur Abend-Wahl, Kassenbon von Hand und die Essenskosten. Gespeichert wird wie bisher.
 */
@Composable
internal fun FoodSettings(todos: List<TodoItem>, onTodosChange: (List<TodoItem>) -> Unit, onKitchenChange: () -> Unit) {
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

    Spacer(Modifier.height(32.dp))
    Label("Kassenbon")
    val receipt = remember { ReceiptState() }
    ReceiptEntry(receipt) { line: ReceiptLine ->
        val kitchen = KitchenStore(context)
        val before = kitchen.pantry
        val after = addToPantry(before, listOf(line.item))
        KitchenReminder.notifyLow(context, newlyLow(before, after))
        kitchen.pantry = after
        line.cents?.let { MealStore(context).setPrice(line.item, it) }
        kitchen.extraShopping = kitchen.extraShopping.filter { it.name.lowercase() != line.item.name.lowercase() }
        onKitchenChange()
    }

    Spacer(Modifier.height(32.dp))
    Label("Essenskosten pro Monat")
    CostOverview(remember { monthCosts(MealStore(context).records) })
}

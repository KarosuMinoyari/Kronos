package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.QuestStore
import de.oscar.tagesplan.logic.millisToNextMinute
import de.oscar.tagesplan.ui.theme.Ink
import kotlinx.coroutines.delay
import java.time.LocalDateTime

private enum class Tab(val label: String) { Heute("Heute"), Kalender("Kalender"), Shop("Shop") }

/**
 * Rahmen der App: Inhalt plus schlichte Leiste unten.
 * @param active nur solange true, läuft die Uhr – genau zum Minutenwechsel.
 */
@Composable
fun KronosApp(active: Boolean, store: QuestStore) {
    val now = rememberNow(active)
    var tab by rememberSaveable { mutableStateOf(Tab.Heute) }
    var quests by remember { mutableStateOf(store.load()) }

    Column(Modifier.fillMaxSize().background(Ink.Background).safeDrawingPadding()) {
        Box(Modifier.weight(1f)) {
            when (tab) {
                Tab.Heute -> StartScreen(now.toLocalTime(), active)
                Tab.Kalender -> CalendarScreen(now)
                Tab.Shop -> ShopScreen(quests.points, quests.doneOn(now.toLocalDate())) { quest ->
                    // Datum frisch holen: die Uhr steht still, solange die App im Hintergrund war.
                    quests = quests.toggle(quest, LocalDateTime.now().toLocalDate())
                    store.save(quests)
                }
            }
        }
        TabBar(tab) { tab = it }
    }
}

/**
 * Aktuelle Uhrzeit, neu genau zum Minutenwechsel. Läuft nur, solange [active];
 * beim Wechsel auf true sofort neu (Handler-Pausen im Tiefschlaf nachholen).
 */
@Composable
fun rememberNow(active: Boolean): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            now = LocalDateTime.now()
            delay(millisToNextMinute(now.toLocalTime()))
        }
    }
    return now
}

@Composable
private fun TabBar(selected: Tab, onSelect: (Tab) -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    Row(Modifier.fillMaxWidth().height(64.dp)) {
        Tab.entries.forEach { t ->
            val isSelected = t == selected
            Column(
                Modifier.weight(1f).height(64.dp).selectable(isSelected, role = Role.Tab) { onSelect(t) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Feiner Strich oben markiert den aktiven Bereich.
                Box(Modifier.width(20.dp).height(1.dp).background(if (isSelected) Ink.Primary else Ink.Background))
                Spacer(Modifier.weight(1f))
                Label(t.label, color = if (isSelected) Ink.Primary else Ink.Tertiary)
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

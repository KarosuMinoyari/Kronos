/*
 * Abschnittsköpfe, Sortier-Chips und verzögertes Umsortieren.
 */
package de.oscar.tagesplan.global.ui

import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.horizontalScroll
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.QuestFx.FX_ROW_MS
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import kotlinx.coroutines.delay

/**
 * Erledigt-Stand, der Änderungen erst nach der Abhak-Animation übernimmt. Zum Sortieren, damit Zeilen nicht
 * unter dem Finger wegspringen.
 *
 * @param done IDs der erledigten Quests
 * @param motion true, wenn Bewegung erlaubt ist
 * @return Menge für die Sortierung
 */
@Composable
internal fun rememberSettled(done: Set<String>, motion: Boolean): Set<String> =
    produceState(done, done, motion) {
        if (motion) delay(FX_ROW_MS)
        value = done
    }.value

/**
 * Überschrift eines Bereichs mit Wert rechts und Haarlinie; [action] optional (z. B. „Bearbeiten“).
 *
 * @param title Titel
 * @param right Wert rechts
 * @param action Text der Aktion, null = keine
 * @param onAction wird bei der Aktion aufgerufen
 */
@Composable
internal fun SectionHeader(title: String, right: String, action: String? = null, onAction: () -> Unit = {}) {
    Spacer(Modifier.height(40.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(title)
        Spacer(Modifier.weight(1f))
        Label(right)
        if (action != null) {
            Spacer(Modifier.width(18.dp))
            Text(action, style = Type.Label, color = Ink.Secondary, modifier = Modifier.clickable(role = Role.Button, onClick = onAction).padding(vertical = 8.dp))
        }
    }
    Spacer(Modifier.height(12.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

/**
 * Sortier-Auswahl: kleine Beschriftungen nebeneinander, die gewählte hell mit Strich darunter.
 *
 * @param options Auswahlmöglichkeiten
 * @param selected aktuell gewählter Eintrag
 * @param label liefert die Beschriftung zu einer Auswahl
 * @param title Titel
 * @param onSelect wird mit der Auswahl aufgerufen
 */
@Composable
internal fun <T> SortChips(options: List<T>, selected: T, label: (T) -> String, title: String = "Sortierung", onSelect: (T) -> Unit) {
    Row(Modifier.fillMaxWidth().horizontalScroll(rememberScrollState()).padding(top = 4.dp), horizontalArrangement = Arrangement.spacedBy(18.dp), verticalAlignment = Alignment.CenterVertically) {
        if (title.isNotEmpty()) Label(title, color = Ink.Tertiary)
        options.forEach { o ->
            val on = o == selected
            Column(Modifier.heightIn(min = 40.dp).selectable(on, role = Role.RadioButton) { onSelect(o) }, verticalArrangement = Arrangement.Center) {
                Label(label(o), color = if (on) Ink.Primary else Ink.Secondary)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(18.dp).height(2.dp).background(if (on) Ink.Primary else Color.Transparent))
            }
        }
    }
}

/*
 * Auswahl der Abend-Variante.
 */
package de.oscar.tagesplan.global.ui

import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.height
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.Evening
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanEditing.timeOf
import de.oscar.tagesplan.global.logik.WeekRules.variantLabel

/**
 * Abend-Wahl vor „ab“: Varianten aus dem Wochenplan; markiert ist die Wahl des Tages, sonst „standard“.
 *
 * @param evening Abend-Wahl des Tages
 * @param choice gewählte Variante
 * @param onPick wird mit der Auswahl aufgerufen
 */
@Composable
internal fun EveningChips(evening: Evening, choice: String?, onPick: (String) -> Unit) {
    Spacer(Modifier.height(20.dp))
    SortChips(evening.variants.keys.toList(), evening.pick(choice), ::variantLabel, title = "Abend ab ${formatClock(timeOf(evening.fromMin))}", onSelect = onPick)
}

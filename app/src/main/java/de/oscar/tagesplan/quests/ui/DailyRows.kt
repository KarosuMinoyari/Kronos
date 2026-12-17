/*
 * Zeilen des Abschnitts „Tagesquests“ in QuestsScreen.kt, die keine normale Quest-Zeile sind: Tauschen und Bonus.
 */
package de.oscar.tagesplan.quests.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type

/**
 * Zeile im Tausch-Modus: Antippen tauscht die Quest.
 *
 * @param quest Quest
 * @param modifier Compose-Modifier
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
internal fun SwapRow(quest: Quest, modifier: Modifier = Modifier, onClick: () -> Unit) {
    Column(modifier.clickable(role = Role.Button, onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Text("↻", style = Type.RowTitle, color = BlockColors.Cyan, modifier = Modifier.width(36.dp))
            Column(Modifier.weight(1f)) {
                Text(quest.title, style = Type.RowTitle, color = Ink.Primary)
                quest.hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
            }
            Label("TAUSCHEN", color = BlockColors.Cyan)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/**
 * Bonus für alle Tagesquests; kommt von selbst.
 *
 * @param done true = erreicht
 * @param amount XP des Bonus
 */
@Composable
internal fun BonusRow(done: Boolean, amount: Int) {
    Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(if (done) "Alle Tagesquests erledigt" else "Bonus für alle", style = Type.RowHint, color = if (done) BlockColors.Green else Ink.Tertiary, modifier = Modifier.weight(1f))
        Text("+$amount", style = Type.Clock, color = if (done) BlockColors.Green else Ink.Tertiary)
    }
}

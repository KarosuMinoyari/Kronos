package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.style.TextDecoration
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.ExtraQuests
import de.oscar.tagesplan.data.Quest
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type

/** Quests: Punktestand und freiwillige Extra-Quests, die Punkte bringen. */
@Composable
fun QuestsScreen(points: Int, doneToday: Set<String>, onToggle: (Quest) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 32.dp)) {
        item {
            PointsHeader(points, "Kein Muss. Nur Bonus.")
            Spacer(Modifier.height(40.dp))
            Row {
                Label("Extra-Quests")
                Spacer(Modifier.weight(1f))
                Label("heute ${ExtraQuests.count { it.id in doneToday }}/${ExtraQuests.size}")
            }
            Spacer(Modifier.height(12.dp))
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        }
        items(ExtraQuests, key = { it.id }) { quest ->
            QuestRow(quest, done = quest.id in doneToday, onToggle = { onToggle(quest) })
        }
    }
}

/** Punktestand groß in Mono, darunter ein kurzer Satz. Auch im Shop. */
@Composable
internal fun PointsHeader(points: Int, note: String) {
    Label("Punkte")
    Spacer(Modifier.height(8.dp))
    Text(
        buildAnnotatedString {
            append("$points")
            withStyle(Type.Unit.toSpanStyle().copy(color = Ink.Secondary)) { append(" P") }
        },
        style = Type.Countdown,
        color = Ink.Primary,
    )
    Spacer(Modifier.height(4.dp))
    Text(note, style = Type.Hint, color = Ink.Tertiary)
}

@Composable
private fun QuestRow(quest: Quest, done: Boolean, onToggle: () -> Unit) {
    Column(Modifier.toggleable(value = done, role = Role.Checkbox, onValueChange = { onToggle() })) {
        Row(Modifier.fillMaxWidth().heightIn(min = 72.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            val box = Modifier.size(18.dp)
            val shape = RoundedCornerShape(3.dp)
            Box(
                if (done) box.background(BlockColors.Green, shape) else box.border(1.5.dp, Ink.Tertiary, shape),
            )
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Text(
                    quest.title,
                    style = Type.RowTitle.copy(textDecoration = if (done) TextDecoration.LineThrough else null),
                    color = if (done) Ink.Tertiary else Ink.Primary,
                )
                quest.hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
            }
            Text("+${quest.points}", style = Type.Clock, color = if (done) Ink.Tertiary else Ink.Secondary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

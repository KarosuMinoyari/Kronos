/*
 * Plan als Liste bearbeiten.
 */
package de.oscar.tagesplan.tagesplan.ui

import de.oscar.tagesplan.global.logik.WakeRules.isAutoScored
import de.oscar.tagesplan.global.logik.TaskRules.levelForPoints
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.validatePlan
import de.oscar.tagesplan.global.ui.ConfirmRow
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalTime

/**
 * Liste aller Blöcke mit aufklappbarem Editor.
 *
 * @param plan Blöcke des Tagesplans
 * @param onPlanChange wird mit dem geänderten Plan aufgerufen
 * @param calendarOn false = ohne Verweis auf den Kalender
 */
@Composable
internal fun PlanEditor(plan: List<PlanBlock>, onPlanChange: (List<PlanBlock>?) -> Unit, calendarOn: Boolean) {
    val blocks = plan.sortedBy { it.start }
    // Index des geöffneten Blocks; blocks.size = neuer Block.
    var editing by remember { mutableStateOf<Int?>(null) }

    Text(
        if (calendarOn) "Verschieben per Ziehen: Kalender → Bearbeiten, Block antippen, dann am Griff ≡ ziehen."
        else "Der Baukasten liegt im Kalender, der ist ausgeschaltet. Hier geht alles über Startzeiten.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp))
    blocks.forEachIndexed { i, block ->
        if (editing == i) {
            BlockEditor(
                initial = block,
                canDelete = blocks.size > 1,
                onSave = { edited -> validated(blocks.toMutableList().apply { set(i, edited) }) { onPlanChange(it); editing = null } },
                onDelete = { onPlanChange(blocks.filterIndexed { j, _ -> j != i }); editing = null },
                onCancel = { editing = null },
            )
        } else {
            PlanRow(block) { editing = i }
        }
    }
    if (editing == blocks.size) {
        BlockEditor(
            initial = PlanBlock("", freeTime(blocks), color = BlockColors.All[blocks.size % BlockColors.All.size]),
            canDelete = false,
            onSave = { new -> validated(blocks + new) { onPlanChange(it); editing = null } },
            onDelete = {},
            onCancel = { editing = null },
        )
    } else {
        TextAction("+ Block hinzufügen", Ink.Primary) { editing = blocks.size }
    }
    ConfirmRow(
        label = "Standard wiederherstellen",
        detail = "",
        confirmText = "Eigene Änderungen gehen verloren. Nochmal tippen.",
        onConfirm = { onPlanChange(null); editing = null },
    )
}

/**
 * Ruft [ok] nur mit gültigem Plan auf; sonst Fehlertext. Rückgabe: Fehler oder null.
 *
 * @param plan Blöcke des Tagesplans
 * @param ok true = erfüllt
 * @return Fehlertext oder null
 */
private fun validated(plan: List<PlanBlock>, ok: (List<PlanBlock>) -> Unit): String? {
    val error = validatePlan(plan)
    if (error == null) ok(plan)
    return error
}

/**
 * Erste volle halbe Stunde ab 12:00, die noch frei ist.
 *
 * @param blocks Blöcke mit Punkten
 * @return Uhrzeit
 */
private fun freeTime(blocks: List<PlanBlock>): LocalTime {
    val taken = blocks.map { it.start }.toSet()
    return (0 until 48).map { LocalTime.NOON.plusMinutes(30L * it) }.first { it !in taken }
}

/**
 * Zeile eines Blocks.
 *
 * @param block Block des Tagesplans
 * @param onClick wird beim Antippen aufgerufen
 */
@Composable
private fun PlanRow(block: PlanBlock, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatClock(block.start), style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(52.dp))
            Box(Modifier.size(8.dp).background(block.color, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(14.dp))
            Text(block.title, style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
            if (block.points > 0) Text(if (isAutoScored(block)) "+${block.points} P  " else "${levelForPoints(block.points)?.label.orEmpty()}  ", style = Type.Clock, color = Ink.Tertiary)
            Text("›", style = Type.RowTitle, color = Ink.Tertiary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

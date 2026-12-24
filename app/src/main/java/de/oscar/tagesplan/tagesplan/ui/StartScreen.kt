/*
 * Tab Heute.
 */
package de.oscar.tagesplan.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.CookBlocks.isCookBlock
import de.oscar.tagesplan.global.logik.Evening
import de.oscar.tagesplan.global.logik.PlanClock.daySegments
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanClock.planStatusAt
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import de.oscar.tagesplan.global.logik.QuestRules.blockQuest
import de.oscar.tagesplan.global.logik.QuestRules.blocksToConfirm
import de.oscar.tagesplan.global.logik.ShopOptions.DefaultFps
import de.oscar.tagesplan.global.logik.Transitions.freshSwitch
import de.oscar.tagesplan.global.ui.ActivityTitle
import de.oscar.tagesplan.global.ui.DrainingBar
import de.oscar.tagesplan.global.ui.EveningChips
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.backdrop
import de.oscar.tagesplan.global.ui.countdown
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.TagesplanTheme
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDate
import java.time.LocalTime

/**
 * Heute: was jetzt dran ist, wie lange noch, was danach kommt. Darunter „Erledigt“ für begonnene Blöcke mit Punkten.
 * [backgroundId] null = kein Hintergrund; [animate] nur, solange die App sichtbar ist und Bewegung erlaubt.
 *
 * @param now aktueller Zeitpunkt
 * @param plan Blöcke des Tagesplans
 * @param doneToday IDs der heute erledigten Quests
 * @param onToggleBlock wird beim Abhaken eines Blocks aufgerufen
 * @param backgroundId Shop-ID des Hintergrunds, null = keiner
 * @param backgroundLevel Stufe des Hintergrunds
 * @param animate true = bewegt zeichnen
 * @param fps Bilder pro Sekunde
 * @param cookHint Hinweis am Koch-Block
 * @param evening Abend-Wahl des Tages
 * @param eveningChoice gewählte Abend-Variante
 * @param onEvening wird mit der gewählten Variante aufgerufen
 * @param mealSlot Essens-Auswahl, die die App-Schale einsetzt
 * @param wakeSlot Weckzeit-Drehrad am Abend, das die App-Schale einsetzt
 */
@Composable
fun StartScreen(
    now: LocalTime,
    plan: List<PlanBlock>,
    doneToday: Set<String> = emptySet(),
    onToggleBlock: (PlanBlock) -> Unit = {},
    backgroundId: String? = null,
    backgroundLevel: Int = 1,
    animate: Boolean = false,
    fps: Int = DefaultFps,
    cookHint: String? = null,
    evening: Evening? = null,
    eveningChoice: String? = null,
    onEvening: (String) -> Unit = {},
    // Slot für die Essens-Auswahl: Heute kennt die Küche nicht, die App-Schale füllt ihn.
    mealSlot: (@Composable () -> Unit)? = null,
    // Slot für das Weckzeit-Drehrad (Heute kennt den Wecker nicht).
    wakeSlot: (@Composable () -> Unit)? = null,
) {
    val status = planStatusAt(now, plan)
    val block = status.current
    val color = block.color
    // Blockwechsel: Übergang über die ganze Fläche (Stil je Phase, fest oder Zufall), nur beim echten Wechsel.
    val swapSeed = LocalDate.now().toEpochDay() * DAY_MINUTES + minuteOf(block.start)

    Row(
        Modifier
            .fillMaxSize()
            .blockTransition(block, block.title, swapSeed, animate && freshSwitch(block.start, now), fps, block.color)
            .backdrop(backgroundId, color, animate, fps, level = backgroundLevel),
    ) {
        // Sanduhr am linken Rand über die ganze Höhe.
        DrainingBar(1f - status.progress, color, Modifier.padding(start = 10.dp, top = 24.dp, bottom = 24.dp).fillMaxHeight())

        Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 28.dp, top = 24.dp, bottom = 24.dp)) {
            // Oberer Teil rollt, falls ein langer Name viel Platz braucht; „Danach“ und Tagesband bleiben unten stehen.
            Column(Modifier.weight(1f).verticalScroll(rememberScrollState())) {
                Row(verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.size(6.dp).background(color, CircleShape))
                    Spacer(Modifier.width(10.dp))
                    Label("Jetzt · seit ${formatClock(block.start)}")
                    Spacer(Modifier.weight(1f))
                    Text(formatClock(now), style = Type.Clock, color = Ink.Secondary)
                }
                Spacer(Modifier.height(24.dp))
                ActivityTitle(block.title)
                block.hint?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, style = Type.Hint, color = Ink.Secondary)
                }
                cookHint?.takeIf { isCookBlock(block) }?.let {
                    Spacer(Modifier.height(6.dp))
                    Text(it, style = Type.Hint, color = block.color)
                }
                Spacer(Modifier.height(28.dp))
                Label("Restzeit")
                Spacer(Modifier.height(6.dp))
                Text(countdown(status.remaining), style = Type.Countdown, color = color)
                evening?.let { EveningChips(it, eveningChoice, onEvening) }
                if (mealSlot != null) {
                    Spacer(Modifier.height(24.dp))
                    mealSlot()
                }

                if (wakeSlot != null) {
                    Spacer(Modifier.height(24.dp))
                    wakeSlot()
                }

                val confirm = blocksToConfirm(plan, now)
                if (confirm.isNotEmpty()) {
                    Spacer(Modifier.height(24.dp))
                    confirm.forEach { b -> DoneRow(b, done = blockQuest(b).id in doneToday) { onToggleBlock(b) } }
                }
                Spacer(Modifier.height(24.dp))
            }

            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
            Spacer(Modifier.height(18.dp))
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(status.next.color, CircleShape))
                Spacer(Modifier.width(10.dp))
                Label("Danach")
                Spacer(Modifier.weight(1f))
                Text(formatClock(status.next.start), style = Type.Clock, color = Ink.Secondary)
            }
            Spacer(Modifier.height(8.dp))
            Text(status.next.title, style = Type.NextTitle, color = Ink.Secondary)
            Spacer(Modifier.height(32.dp))
            DayStrip(now, plan)
        }
    }
}

/**
 * „Erledigt“ für einen begonnenen Block: Kästchen in Blockfarbe, Startzeit, Punkte. Nochmal tippen nimmt zurück.
 *
 * @param block Block des Tagesplans
 * @param done true = bereits erledigt
 * @param onToggle wird beim Ab- und Anwählen aufgerufen
 */
@Composable
private fun DoneRow(block: PlanBlock, done: Boolean, onToggle: () -> Unit) {
    Row(
        Modifier
            .fillMaxWidth()
            .heightIn(min = 48.dp)
            .toggleable(done, role = Role.Checkbox) { onToggle() },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        val box = Modifier.size(18.dp)
        val shape = RoundedCornerShape(3.dp)
        Box(if (done) box.background(block.color, shape) else box.border(1.5.dp, block.color.copy(alpha = 0.7f), shape))
        Spacer(Modifier.width(14.dp))
        Text(formatClock(block.start), style = Type.Clock, color = Ink.Tertiary)
        Spacer(Modifier.width(10.dp))
        Text(
            if (done) "${block.title} erledigt" else "${block.title} erledigt?",
            style = Type.RowTitle.copy(fontSize = 16.sp),
            color = if (done) Ink.Secondary else Ink.Primary,
            modifier = Modifier.weight(1f),
            maxLines = 1,
            overflow = TextOverflow.Ellipsis,
        )
        Text("+${blockQuest(block).points} XP", style = Type.Clock, color = if (done) block.color else Ink.Secondary)
    }
}

/**
 * Der ganze Tag als Band in Blockfarben; Vergangenes gedimmt, Strich bei jetzt.
 *
 * @param now aktueller Zeitpunkt
 * @param plan Blöcke des Tagesplans
 */
@Composable
private fun DayStrip(now: LocalTime, plan: List<PlanBlock>) {
    val nowSec = now.toSecondOfDay()
    val day = 24f * 3600
    BoxWithConstraints(Modifier.fillMaxWidth().height(14.dp), contentAlignment = Alignment.CenterStart) {
        Row(Modifier.fillMaxWidth().height(4.dp)) {
            daySegments(plan).forEach { s ->
                val alpha = if (s.endSec <= nowSec) 0.25f else 1f
                Box(Modifier.weight((s.endSec - s.startSec).toFloat()).fillMaxHeight().padding(end = 1.dp).background(s.block.color.copy(alpha = alpha)))
            }
        }
        Box(Modifier.offset(x = maxWidth * (nowSec / day) - 1.dp).width(2.dp).fillMaxHeight().background(Ink.Primary))
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        listOf("00", "06", "12", "18", "24").forEachIndexed { i, h ->
            if (i > 0) Spacer(Modifier.weight(1f))
            Text(h, style = Type.Clock, color = Ink.Tertiary)
        }
    }
}

/** Vorschau in Android Studio. */
@Preview(showBackground = true, backgroundColor = 0xFF0A0C10, heightDp = 780)
@Composable
private fun StartScreenPreview() {
    TagesplanTheme { StartScreen(LocalTime.of(13, 40), DefaultPlan) }
}

package de.oscar.tagesplan.ui

import java.time.LocalDateTime
import java.time.LocalDate
import de.oscar.tagesplan.logic.DAY_MINUTES
import de.oscar.tagesplan.logic.minuteOf
import de.oscar.tagesplan.logic.freshSwitch
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.logic.DefaultFps
import de.oscar.tagesplan.logic.blockQuest
import de.oscar.tagesplan.logic.blocksToConfirm
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.logic.daySegments
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.isCookBlock
import de.oscar.tagesplan.logic.planStatusAt
import de.oscar.tagesplan.logic.remainingMinutes
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.TagesplanTheme
import de.oscar.tagesplan.ui.theme.Type
import de.oscar.tagesplan.logic.Evening
import de.oscar.tagesplan.logic.timeOf
import de.oscar.tagesplan.logic.variantLabel
import java.time.Duration
import java.time.LocalTime

/**
 * Heute: was jetzt dran ist, wie lange noch, was danach kommt. Darunter „Erledigt“ für begonnene Blöcke mit Punkten.
 * [backgroundId] null = kein Hintergrund; [animate] nur, solange die App sichtbar ist und Bewegung erlaubt.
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
    meals: MealUi? = null,
    today: LocalDateTime? = null,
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
                if (meals != null && today != null) {
                    Spacer(Modifier.height(24.dp))
                    MealCheck(meals, today, plan, animate, snackList = true)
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

/** „Erledigt“ für einen begonnenen Block: Kästchen in Blockfarbe, Startzeit, XP nach Stufe (Tagesbudget). Nochmal tippen nimmt zurück. */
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

private val ActivityTitleMax = 68f
private val ActivityTitleMin = 34f

/**
 * Name der aktuellen Aktivität, groß. Lange Namen brechen an Wortgrenzen um (höchstens 3 Zeilen);
 * passt es so nicht oder müsste ein Wort getrennt werden, wird die Schrift schrittweise kleiner. Nie abgeschnitten.
 */
@Composable
internal fun ActivityTitle(text: String, modifier: Modifier = Modifier) {
    var size by remember(text) { mutableFloatStateOf(ActivityTitleMax) }
    var ready by remember(text) { mutableStateOf(false) }
    Text(
        text,
        style = Type.Title.copy(fontSize = size.sp),
        color = Ink.Primary,
        maxLines = 3,
        modifier = modifier.drawWithContent { if (ready) drawContent() },
        onTextLayout = { r ->
            val wordSplit = (0 until r.lineCount - 1).any { i ->
                val end = r.getLineEnd(i)
                end in 1 until text.length && !text[end - 1].isWhitespace() && !text[end].isWhitespace() && text[end - 1] != '-'
            }
            if ((r.hasVisualOverflow || wordSplit) && size > ActivityTitleMin) size = maxOf(size * 0.9f, ActivityTitleMin) else ready = true
        },
    )
}

@Composable
fun Label(text: String, color: Color = Ink.Tertiary) {
    Text(text.uppercase(), style = Type.Label, color = color)
}

/** "4 Std 18 Min" mit Mono-Ziffern und kleinen Einheiten. */
internal fun countdown(remaining: Duration): AnnotatedString {
    val minutes = remainingMinutes(remaining)
    val unit = Type.Unit.toSpanStyle().copy(color = Ink.Secondary)
    return buildAnnotatedString {
        if (minutes >= 60) {
            append("${minutes / 60}")
            withStyle(unit) { append(" Std  ") }
            append("%02d".format(minutes % 60)) // Mono-Ziffern: "4 Std 05 Min" springt nicht
        } else {
            append("$minutes")
        }
        withStyle(unit) { append(" Min") }
    }
}

/**
 * Sanduhr: schlanke senkrechte Leiste, der gefüllte Teil ist die Restzeit in der
 * Blockfarbe und sitzt unten, sodass sie von oben nach unten abläuft.
 */
/** Breite der Sanduhr-Leiste überall (Heute und Sperrbildschirm-Karte). */
val DrainingBarWidth = 15.dp

@Composable
internal fun DrainingBar(remainingFraction: Float, color: Color, modifier: Modifier, brush: Brush = SolidColor(color)) {
    val shape = RoundedCornerShape(50)
    Box(modifier.width(DrainingBarWidth).background(Ink.Track, shape), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(remainingFraction.coerceIn(0f, 1f)).background(brush, shape))
    }
}

/** Der ganze Tag als Band in Blockfarben; Vergangenes gedimmt, Strich bei jetzt. */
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

@Preview(showBackground = true, backgroundColor = 0xFF0A0C10, heightDp = 780)
@Composable
private fun StartScreenPreview() {
    TagesplanTheme { StartScreen(LocalTime.of(13, 40), DefaultPlan) }
}

/** Abend-Wahl vor „ab“: Varianten aus dem Wochenplan; markiert ist die Wahl des Tages, sonst „standard“. */
@Composable
internal fun EveningChips(evening: Evening, choice: String?, onPick: (String) -> Unit) {
    Spacer(Modifier.height(20.dp))
    SortChips(evening.variants.keys.toList(), evening.pick(choice), ::variantLabel, title = "Abend ab ${formatClock(timeOf(evening.fromMin))}", onSelect = onPick)
}

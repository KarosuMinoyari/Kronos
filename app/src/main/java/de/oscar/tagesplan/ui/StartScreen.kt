package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.IntrinsicSize
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.offset
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.tooling.preview.Preview
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.DefaultPlan
import de.oscar.tagesplan.lock.LockCardSetting
import de.oscar.tagesplan.logic.daySegments
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.planStatusAt
import de.oscar.tagesplan.logic.remainingMinutes
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.TagesplanTheme
import de.oscar.tagesplan.ui.theme.Type
import java.time.Duration
import java.time.LocalTime

/** Heute: was jetzt dran ist, wie lange noch, was danach kommt. [active]: App sichtbar. */
@Composable
fun StartScreen(now: LocalTime, active: Boolean) {
    val status = planStatusAt(now, DefaultPlan)
    val block = status.current

    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 24.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("Jetzt")
            Spacer(Modifier.weight(1f))
            Text(formatClock(now), style = Type.Clock, color = Ink.Secondary)
        }
        Spacer(Modifier.height(28.dp))

        Row(Modifier.height(IntrinsicSize.Min)) {
            DrainingBar(1f - status.progress, block.color, Modifier.width(3.dp).fillMaxHeight())
            Spacer(Modifier.width(20.dp))
            Column {
                Text(block.title, style = Type.Title, color = Ink.Primary)
                block.hint?.let {
                    Spacer(Modifier.height(12.dp))
                    Text(it, style = Type.Hint, color = Ink.Secondary)
                }
            }
        }
        Spacer(Modifier.height(36.dp))
        Text("noch", style = Type.Hint, color = Ink.Tertiary)
        Text(countdown(status.remaining), style = Type.Countdown, color = Ink.Primary)

        Spacer(Modifier.weight(1f))

        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        Spacer(Modifier.height(20.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            Label("Danach")
            Spacer(Modifier.weight(1f))
            Text(formatClock(status.next.start), style = Type.Clock, color = Ink.Secondary)
        }
        Spacer(Modifier.height(8.dp))
        Text(status.next.title, style = Type.NextTitle, color = Ink.Secondary)
        Spacer(Modifier.height(32.dp))
        DayStrip(now)
        Spacer(Modifier.height(12.dp))
        LockCardSetting(active)
    }
}

@Composable
fun Label(text: String, color: Color = Ink.Tertiary) {
    Text(text.uppercase(), style = Type.Label, color = color)
}

/** "4 Std 18 Min" mit großen Zahlen und kleinen Einheiten. */
internal fun countdown(remaining: Duration): AnnotatedString {
    val minutes = remainingMinutes(remaining)
    val unit = Type.Unit.toSpanStyle().copy(color = Ink.Secondary)
    return buildAnnotatedString {
        if (minutes >= 60) {
            append("${minutes / 60}")
            withStyle(unit) { append(" Std  ") }
        }
        append("${minutes % 60}")
        withStyle(unit) { append(" Min") }
    }
}

/** Senkrechte Leiste in der Blockfarbe; der Rest sitzt unten und läuft von oben ab. */
@Composable
internal fun DrainingBar(remainingFraction: Float, color: Color, modifier: Modifier) {
    val shape = RoundedCornerShape(50)
    Box(modifier.background(Ink.Hairline, shape), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(remainingFraction.coerceIn(0f, 1f)).background(color, shape))
    }
}

/** Der ganze Tag als dünnes Band in Blockfarben; Vergangenes gedimmt, Strich bei jetzt. */
@Composable
private fun DayStrip(now: LocalTime) {
    val nowSec = now.toSecondOfDay()
    val day = 24f * 3600
    BoxWithConstraints(Modifier.fillMaxWidth().height(12.dp), contentAlignment = Alignment.CenterStart) {
        Row(Modifier.fillMaxWidth().height(3.dp)) {
            daySegments(DefaultPlan).forEach { s ->
                val alpha = if (s.endSec <= nowSec) 0.3f else 1f
                Box(Modifier.weight((s.endSec - s.startSec).toFloat()).fillMaxHeight().background(s.block.color.copy(alpha = alpha)))
            }
        }
        Box(Modifier.offset(x = maxWidth * (nowSec / day) - 1.dp).width(2.dp).fillMaxHeight().background(Ink.Primary))
    }
    Spacer(Modifier.height(6.dp))
    Row(Modifier.fillMaxWidth()) {
        listOf("00", "06", "12", "18", "24").forEachIndexed { i, h ->
            if (i > 0) Spacer(Modifier.weight(1f))
            Text(h, style = Type.Label, color = Ink.Tertiary)
        }
    }
}

@Preview(showBackground = true, backgroundColor = 0xFF0D0E10, heightDp = 780)
@Composable
private fun StartScreenPreview() {
    TagesplanTheme { StartScreen(LocalTime.of(13, 40), active = false) }
}

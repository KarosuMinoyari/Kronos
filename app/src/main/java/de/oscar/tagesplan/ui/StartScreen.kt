package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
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
import de.oscar.tagesplan.logic.planStatusAt
import de.oscar.tagesplan.logic.remainingMinutes
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.TagesplanTheme
import de.oscar.tagesplan.ui.theme.Type
import java.time.Duration
import java.time.LocalTime

/** Heute: was jetzt dran ist, wie lange noch, was danach kommt. */
@Composable
fun StartScreen(now: LocalTime, plan: List<PlanBlock>) {
    val status = planStatusAt(now, plan)
    val block = status.current

    Row(Modifier.fillMaxSize()) {
        // Sanduhr am linken Rand über die ganze Höhe.
        DrainingBar(1f - status.progress, block.color, Modifier.padding(start = 10.dp, top = 24.dp, bottom = 24.dp).fillMaxHeight())

        Column(Modifier.fillMaxSize().padding(start = 22.dp, end = 28.dp, top = 24.dp, bottom = 24.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.size(6.dp).background(block.color, CircleShape))
                Spacer(Modifier.width(10.dp))
                Label("Jetzt · seit ${formatClock(block.start)}")
                Spacer(Modifier.weight(1f))
                Text(formatClock(now), style = Type.Clock, color = Ink.Secondary)
            }
            Spacer(Modifier.height(28.dp))
            Text(block.title, style = Type.Title, color = Ink.Primary)
            block.hint?.let {
                Spacer(Modifier.height(12.dp))
                Text(it, style = Type.Hint, color = Ink.Secondary)
            }
            Spacer(Modifier.height(32.dp))
            Label("Restzeit")
            Spacer(Modifier.height(6.dp))
            Text(countdown(status.remaining), style = Type.Countdown, color = block.color)

            Spacer(Modifier.weight(1f))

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

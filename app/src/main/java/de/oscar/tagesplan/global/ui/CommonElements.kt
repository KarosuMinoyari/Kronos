/*
 * Kleine Bausteine mehrerer Bildschirme: Label, großer Titel, Restzeit, Sanduhr.
 */
package de.oscar.tagesplan.global.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithContent
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.text.AnnotatedString
import androidx.compose.ui.text.buildAnnotatedString
import androidx.compose.ui.text.withStyle
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.logik.PlanClock.remainingMinutes
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.Duration

/** Schriftgröße des Aktivitätsnamens in sp */
private val ActivityTitleMax = 68f

/** Kleiner wird er auch bei langen Namen nicht */
private val ActivityTitleMin = 34f

/**
 * Sanduhr: schlanke senkrechte Leiste, der gefüllte Teil ist die Restzeit in der
 * Blockfarbe und sitzt unten, sodass sie von oben nach unten abläuft.
 */
/** Breite der Sanduhr-Leiste überall (Heute und Sperrbildschirm-Karte). */
val DrainingBarWidth = 15.dp

/**
 * Name der aktuellen Aktivität, groß. Lange Namen brechen an Wortgrenzen um (höchstens 3 Zeilen);
 * passt es so nicht oder müsste ein Wort getrennt werden, wird die Schrift schrittweise kleiner. Nie abgeschnitten.
 *
 * @param text Text
 * @param modifier Compose-Modifier
 */
@Composable
internal fun ActivityTitle(text: String, modifier: Modifier = Modifier) {
    var size by remember(text) { mutableFloatStateOf(ActivityTitleMax) }
    // true = passende Schriftgröße gefunden; vorher nicht zeichnen (kein Flackern)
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

/**
 * Kleine Beschriftung in Versalien.
 *
 * @param text Text
 * @param color Farbe
 */
@Composable
fun Label(text: String, color: Color = Ink.Tertiary) {
    Text(text.uppercase(), style = Type.Label, color = color)
}

/**
 * "4 Std 18 Min" mit Mono-Ziffern und kleinen Einheiten.
 *
 * @param remaining verbleibende Zeit
 * @return formatierter Text
 */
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
 * Sanduhr-Leiste, die von oben nach unten abläuft.
 *
 * @param remainingFraction noch verbleibender Anteil (0 bis 1)
 * @param color Farbe
 * @param modifier Compose-Modifier
 * @param brush Füllung
 */
@Composable
internal fun DrainingBar(remainingFraction: Float, color: Color, modifier: Modifier, brush: Brush = SolidColor(color)) {
    val shape = RoundedCornerShape(50)
    Box(modifier.width(DrainingBarWidth).background(Ink.Track, shape), contentAlignment = Alignment.BottomCenter) {
        Box(Modifier.fillMaxWidth().fillMaxHeight(remainingFraction.coerceIn(0f, 1f)).background(brush, shape))
    }
}

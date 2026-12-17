/*
 * Anzeige der Tagesbewertung.
 */
package de.oscar.tagesplan.quests.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.RatedDay
import de.oscar.tagesplan.global.logik.Grade
import de.oscar.tagesplan.global.logik.RatingRules.RATING_BLOCKS_MAX
import de.oscar.tagesplan.global.logik.RatingRules.RATING_QUEST_BONUS_MAX
import de.oscar.tagesplan.global.logik.RatingRules.RATING_RHYTHM_MAX
import de.oscar.tagesplan.global.logik.RatingRules.STREAK_THRESHOLD
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDate
import java.time.format.DateTimeFormatter
import java.util.Locale

/** Datum des bewerteten Tages */
private val RATING_DATE = DateTimeFormatter.ofPattern("EEEE, d. MMMM", Locale.GERMAN)

/**
 * Tages-Rating des zuletzt bewerteten Tages: Note und Zahl groß, darunter die drei Teile und die Streak.
 *
 * @param rated bewerteter Tag
 * @param streak aktueller Streak in Tagen
 */
@Composable
internal fun DayRatingCard(rated: RatedDay, streak: Int) {
    val r = rated.rating
    val color = when (r.grade) {
        Grade.S -> BlockColors.Yellow
        Grade.A -> BlockColors.Green
        Grade.B -> BlockColors.Cyan
        Grade.C -> Ink.Secondary
    }
    Spacer(Modifier.height(28.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label(if (rated.day == LocalDate.now().minusDays(1)) "Gestern" else rated.day.format(RATING_DATE))
        Spacer(Modifier.weight(1f))
        Label(if (r.passed) "Geschafft" else "Unter $STREAK_THRESHOLD", color = if (r.passed) BlockColors.Green else Ink.Tertiary)
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        Text(r.grade.name, style = Type.Countdown, color = color)
        Spacer(Modifier.width(16.dp))
        Text("${r.total}", style = Type.Countdown.copy(fontSize = Type.NextTitle.fontSize), color = Ink.Primary, modifier = Modifier.padding(bottom = 6.dp))
        Text(" / 100", style = Type.Clock, color = Ink.Tertiary, modifier = Modifier.padding(bottom = 9.dp))
    }
    Spacer(Modifier.height(10.dp))
    RatingPart("Rhythmus" + if (r.rhythmMeasured) "" else " (geschätzt, Wecker aus)", r.rhythm, RATING_RHYTHM_MAX)
    RatingPart("Zeitblöcke", r.blocks, RATING_BLOCKS_MAX)
    RatingPart("Quest-Bonus", r.bonus, RATING_QUEST_BONUS_MAX, prefix = "+")
    Spacer(Modifier.height(8.dp))
    Text(
        if (streak > 0) "Streak: $streak ${if (streak == 1) "Tag" else "Tage"} ab $STREAK_THRESHOLD Punkten" else "Streak: noch keine. Ab $STREAK_THRESHOLD Punkten zählt ein Tag.",
        style = Type.RowHint, color = Ink.Secondary,
    )
}

/**
 * Ein Teil der Bewertung als Balken.
 *
 * @param label Beschriftung
 * @param value erreichte Punkte
 * @param max Höchstwert
 * @param prefix Zeichen vor dem Wert
 */
@Composable
internal fun RatingPart(label: String, value: Int, max: Int, prefix: String = "") {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.weight(1f))
        Box(Modifier.width(72.dp).height(2.dp).background(Ink.Track)) {
            Box(Modifier.fillMaxWidth(value.toFloat() / max).height(2.dp).background(Ink.Secondary))
        }
        Spacer(Modifier.width(12.dp))
        Text("$prefix$value/$max", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(64.dp))
    }
}

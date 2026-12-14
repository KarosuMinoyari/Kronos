package de.oscar.tagesplan.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.logic.DayRating
import de.oscar.tagesplan.logic.NIGHT_ALPHA
import de.oscar.tagesplan.logic.RATING_BLOCKS_MAX
import de.oscar.tagesplan.logic.RATING_QUEST_BONUS_MAX
import de.oscar.tagesplan.logic.RATING_RHYTHM_MAX
import de.oscar.tagesplan.logic.STREAK_THRESHOLD
import de.oscar.tagesplan.logic.StreakDay
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalDate
import java.time.LocalTime

/** Was die Karte nachts zeigt: vorläufiges Rating des Tages [day] und die Streak bis zum Vortag. */
data class NightRating(val day: LocalDate, val since: LocalTime, val rating: DayRating, val streak: Int)

/** Gedimmt und ohne jede Bewegung: Note, Punkte, Flamme für diesen Tag, die drei Teile, Streak und Schwelle. */
@Composable
internal fun NightPanel(night: NightRating) {
    val r = night.rating
    val flame = remember { PathParser().parsePathString(FLAME).toPath() }
    Column(Modifier.fillMaxWidth().alpha(NIGHT_ALPHA)) {
        Label("Vorläufig · Stand ${formatClock(night.since)}")
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text(r.grade.name, style = Type.Countdown, color = Ink.Secondary)
            Spacer(Modifier.width(14.dp))
            Text("${r.total} / 100", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.weight(1f))
            FlameMark(StreakDay(night.day, r.total, future = false), flame)
        }
        RatingPart("Rhythmus" + if (r.rhythmMeasured) "" else " (geschätzt)", r.rhythm, RATING_RHYTHM_MAX)
        RatingPart("Zeitblöcke", r.blocks, RATING_BLOCKS_MAX)
        RatingPart("Quest-Bonus", r.bonus, RATING_QUEST_BONUS_MAX, prefix = "+")
        Spacer(Modifier.height(4.dp))
        Text(
            "Streak ${night.streak} · " + if (r.passed) "$STREAK_THRESHOLD erreicht" else "noch ${STREAK_THRESHOLD - r.total} bis $STREAK_THRESHOLD",
            style = Type.RowHint, color = Ink.Secondary,
        )
    }
}

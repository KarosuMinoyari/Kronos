/*
 * Saison-Anzeige oben im Quests-Tab (QuestsScreen.kt): laufender Rang, XP, Stufe, Rückenwind und einmalig die
 * Rückschau der letzten Saison. Alle Werte kommen aus dem Protokoll (global/logik/Xp.kt).
 */
package de.oscar.tagesplan.quests.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.QuestState
import de.oscar.tagesplan.global.logik.Rank
import de.oscar.tagesplan.global.logik.SeasonResult
import de.oscar.tagesplan.global.logik.XpRules.catchUpLeft
import de.oscar.tagesplan.global.logik.XpRules.levelFor
import de.oscar.tagesplan.global.logik.XpRules.rankOf
import de.oscar.tagesplan.global.logik.XpRules.seasonOf
import de.oscar.tagesplan.global.logik.XpRules.seasonResult
import de.oscar.tagesplan.global.logik.XpRules.seasonXp
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDate

/**
 * Farbe eines Rangs.
 *
 * @param rank Rang
 * @return Farbe
 */
private fun rankColor(rank: Rank): Color = when (rank) {
    Rank.Bronze -> BlockColors.Orange
    Rank.Silver -> Ink.Primary
    Rank.Gold -> BlockColors.Yellow
    Rank.Platinum -> BlockColors.Cyan
    Rank.Diamond -> BlockColors.Violet
}

/**
 * Laufende Saison: Rang groß, Saison-XP, Fortschritt zum nächsten Rang, Stufe über alle Saisons, Rückenwind.
 *
 * @param quests Punktestand mit Protokoll
 * @param today heutiges Datum
 * @param seasons abgeschlossene Saisons, neueste zuerst
 */
@Composable
internal fun SeasonCard(quests: QuestState, today: LocalDate, seasons: List<SeasonResult>) {
    val season = seasonOf(today)
    val xp = seasonXp(quests.awards, season)
    val rank = rankOf(xp)
    val next = rank.next
    val level = levelFor(quests.xp)
    val wind = catchUpLeft(quests.awards, today)
    val left = season.daysLeft(today)
    Spacer(Modifier.height(28.dp))
    Row(verticalAlignment = Alignment.CenterVertically) {
        Label("Saison ${season.number} · noch $left ${if (left == 1) "Tag" else "Tage"}")
        Spacer(Modifier.weight(1f))
        Label("Stufe ${level.level}", color = Ink.Secondary)
    }
    Spacer(Modifier.height(8.dp))
    Row(verticalAlignment = Alignment.Bottom) {
        Text(rank.label, style = Type.NextTitle, color = rankColor(rank))
        Spacer(Modifier.width(14.dp))
        Text("$xp XP", style = Type.Clock, color = Ink.Secondary, modifier = Modifier.padding(bottom = 3.dp))
    }
    Spacer(Modifier.height(10.dp))
    val share = next?.let { (xp - rank.minXp).toFloat() / (it.minXp - rank.minXp) } ?: 1f
    Box(Modifier.fillMaxWidth().height(2.dp).background(Ink.Track)) {
        Box(Modifier.fillMaxWidth(share.coerceIn(0f, 1f)).height(2.dp).background(rankColor(rank)))
    }
    Spacer(Modifier.height(8.dp))
    Text(next?.let { "Noch ${it.minXp - xp} XP bis ${it.label}" } ?: "Höchster Rang dieser Saison", style = Type.RowHint, color = Ink.Secondary)
    Text("Stufe ${level.level}: ${level.into}/${level.need} XP bis Stufe ${level.level + 1}", style = Type.RowHint, color = Ink.Tertiary)
    if (wind > 0) Text("Rückenwind: die nächsten $wind XP zählen doppelt", style = Type.RowHint, color = BlockColors.Yellow)
    if (seasons.isNotEmpty()) {
        Text("Bisher: " + seasons.take(3).joinToString(" · ") { "S${it.number} ${it.rank.label}" }, style = Type.RowHint, color = Ink.Tertiary)
    }
}

/**
 * Rückschau der letzten Saison, einmal nach ihrem Ende; „OK“ blendet sie aus.
 *
 * @param quests Punktestand mit Protokoll
 * @param today heutiges Datum
 * @param seasons abgeschlossene Saisons
 * @param seen bis zu dieser Saisonnummer schon gesehen
 * @param onSeen wird mit der laufenden Saisonnummer aufgerufen
 */
@Composable
internal fun SeasonRecap(quests: QuestState, today: LocalDate, seasons: List<SeasonResult>, seen: Int, onSeen: (Int) -> Unit) {
    val current = seasonOf(today)
    if (seen >= current.number) return
    val previous = seasonOf(current.start.minusDays(1))
    val result = seasons.firstOrNull { it.number == previous.number } ?: seasonResult(quests.awards, previous)
    if (result.xp <= 0) return
    Spacer(Modifier.height(20.dp))
    Column(
        Modifier
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(4.dp))
            .border(1.dp, rankColor(result.rank).copy(alpha = 0.6f), RoundedCornerShape(4.dp))
            .padding(18.dp),
    ) {
        Label("Saison ${result.number} vorbei")
        Spacer(Modifier.height(8.dp))
        Text(result.rank.label, style = Type.NextTitle, color = rankColor(result.rank))
        Spacer(Modifier.height(6.dp))
        Text("${result.xp} XP · beste Woche ${result.bestWeek} XP", style = Type.RowHint, color = Ink.Secondary)
        Text("Die neue Saison beginnt bei Bronze. Stufe und Punkte bleiben.", style = Type.RowHint, color = Ink.Tertiary)
        TextAction("OK", BlockColors.Green) { onSeen(current.number) }
    }
}

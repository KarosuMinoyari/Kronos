/*
 * Tab Quests: Saison (SeasonCard.kt), Tages-Rating, Streak, Extra-Quests und darunter die eigenen Aufgaben
 * (TodoSection.kt). Den Stand hält app/KronosApp.kt.
 */
package de.oscar.tagesplan.quests.ui

import de.oscar.tagesplan.global.logik.SeasonResult
import de.oscar.tagesplan.global.logik.QuestState
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyListScope
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.ExtraQuests
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.daten.RatedDay
import de.oscar.tagesplan.global.logik.QuestSort
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SectionHeader
import de.oscar.tagesplan.global.ui.SortChips
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.quests.logik.QuestSorting.sortQuests
import java.time.LocalDate

/**
 * Quests: Saison, Morgen-Wertung des Weckers, freiwillige Extra-Quests (sortierbar) und eigene Aufgaben
 * ([todoSection]). Das Guthaben steht oben in der Kopfzeile.
 *
 * @param quests Punktestand, XP und erledigte Quests
 * @param settledDone Erledigt-Stand für die Sortierung (nach der Animation)
 * @param onToggle wird beim Ab- und Anwählen aufgerufen
 * @param sort gewählte Sortierung
 * @param onSort wird mit der neuen Sortierung aufgerufen
 * @param morningSummary Morgen-Wertung des Weckers, null = keine
 * @param rating Tagesbewertung
 * @param streak aktueller Streak in Tagen
 * @param ratings Tagespunkte je Datum
 * @param today heutiges Datum
 * @param seasons abgeschlossene Saisons
 * @param seasonSeen bis zu dieser Saison ist die Rückschau gesehen
 * @param onSeasonSeen wird beim Ausblenden der Rückschau aufgerufen
 * @param todos Abschnitt der eigenen Aufgaben
 */
@Composable
fun QuestsScreen(
    quests: QuestState,
    settledDone: Set<String>,
    onToggle: (Quest) -> Unit,
    sort: QuestSort,
    onSort: (QuestSort) -> Unit,
    morningSummary: String? = null,
    rating: RatedDay? = null,
    streak: Int = 0,
    ratings: Map<LocalDate, Int> = emptyMap(),
    today: LocalDate = LocalDate.now(),
    seasons: List<SeasonResult> = emptyList(),
    seasonSeen: Int = Int.MAX_VALUE,
    onSeasonSeen: (Int) -> Unit = {},
    todos: LazyListScope.() -> Unit = {},
) {
    val doneToday = quests.doneOn(today)
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 32.dp)) {
        item {
            Text("Kein Muss. Nur Bonus.", style = Type.Hint, color = Ink.Tertiary)
            SeasonRecap(quests, today, seasons, seasonSeen, onSeasonSeen)
            SeasonCard(quests, today, seasons)
            rating?.let { DayRatingCard(it, streak) }
            StreakOverview(ratings, today)
            morningSummary?.let {
                Spacer(Modifier.height(28.dp))
                Label("Heute Morgen")
                Spacer(Modifier.height(8.dp))
                it.lines().forEach { line -> Text(line, style = Type.RowHint, color = Ink.Secondary) }
            }
            SectionHeader("Extra-Quests", "heute ${ExtraQuests.count { it.id in doneToday }}/${ExtraQuests.size}")
            SortChips(QuestSort.entries, sort, { it.label }, onSelect = onSort)
        }
        // Sortiert nach dem „gesetzten“ Stand: eine gerade abgehakte Quest springt erst nach ihrer Animation.
        items(sortQuests(ExtraQuests, sort, settledDone), key = { it.id }) { quest ->
            val done = quest.id in doneToday
            val amount = if (done) quests.paid(quest.id, today) ?: quest.points else quests.payable(quest, today)
            QuestRow(quest, done = done, onToggle = { onToggle(quest) }, amount = amount, modifier = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = glideSpec()))
        }
        todos()
    }
}

/*
 * Tab Quests: Saison (SeasonCard.kt), eigene Aufgaben (TodoSection.kt), Tagesquests (DailyRows.kt), darunter Tages-Rating,
 * Streak und Morgen-Wertung. Den Stand hält app/KronosApp.kt.
 */
package de.oscar.tagesplan.quests.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.runtime.remember
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.getValue
import de.oscar.tagesplan.global.logik.DAILY_BONUS_ID
import de.oscar.tagesplan.global.logik.DAILY_ALL_BONUS
import de.oscar.tagesplan.global.daten.DailyDay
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
 * Quests: oben die Saison, dann die eigenen Aufgaben ([todoSection]), dann die zufälligen Tagesquests (sortierbar, einmal am
 * Tag tauschen), darunter Tages-Rating, Streak und Morgen-Wertung. Das Guthaben steht oben in der Kopfzeile.
 *
 * @param quests Punktestand, XP und erledigte Quests
 * @param settledDone Erledigt-Stand für die Sortierung (nach der Animation)
 * @param onToggle wird beim Ab- und Anwählen aufgerufen
 * @param daily Tagesquests von heute, null = noch nicht gezogen
 * @param onReroll wird mit dem Platz der zu tauschenden Quest aufgerufen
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
    daily: DailyDay?,
    onReroll: (Int) -> Unit,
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
    // true = nächster Tipp auf eine Quest tauscht sie
    var swapping by remember { mutableStateOf(false) }
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, bottom = 32.dp)) {
        item {
            SeasonRecap(quests, today, seasons, seasonSeen, onSeasonSeen)
            SeasonCard(quests, today, seasons)
        }
        todos()
        if (daily != null) item {
            val open = daily.quests.any { it.id !in doneToday }
            SectionHeader(
                "Tagesquests",
                "heute ${daily.quests.count { it.id in doneToday }}/${daily.quests.size}",
                action = when {
                    swapping -> "ABBRECHEN"
                    !daily.rerolled && open -> "TAUSCHEN"
                    else -> null
                },
            ) { swapping = !swapping }
            if (swapping) {
                Text("Offene Quest antippen, um sie zu tauschen. Einmal am Tag.", style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 10.dp))
            } else {
                SortChips(QuestSort.entries, sort, { it.label }, onSelect = onSort)
            }
        }
        if (daily != null) {
            // Sortiert nach dem „gesetzten“ Stand: eine gerade abgehakte Quest springt erst nach ihrer Animation.
            items(sortQuests(daily.quests.map { it.quest }, sort, settledDone), key = { it.id }) { quest ->
                val dq = daily.quests.first { it.id == quest.id }
                val done = quest.id in doneToday
                val shown = quest.copy(hint = listOfNotNull(dq.category.label, dq.tier.label, dq.hint, "zählt automatisch".takeIf { dq.auto }).joinToString(" · "))
                val mod = Modifier.animateItem(fadeInSpec = null, fadeOutSpec = null, placementSpec = glideSpec())
                if (swapping && !done) {
                    SwapRow(shown, mod) {
                        onReroll(daily.quests.indexOfFirst { it.id == quest.id })
                        swapping = false
                    }
                } else {
                    val amount = if (done) quests.paid(quest.id, today) ?: quest.points else quest.points
                    QuestRow(shown, done = done, onToggle = { onToggle(quest) }, amount = amount, locked = dq.auto, modifier = mod)
                }
            }
            item(key = DAILY_BONUS_ID) { BonusRow(DAILY_BONUS_ID in doneToday, quests.paid(DAILY_BONUS_ID, today) ?: DAILY_ALL_BONUS) }
        }
        item {
            rating?.let { DayRatingCard(it, streak) }
            StreakOverview(ratings, today)
            morningSummary?.let {
                Spacer(Modifier.height(28.dp))
                Label("Heute Morgen")
                Spacer(Modifier.height(8.dp))
                it.lines().forEach { line -> Text(line, style = Type.RowHint, color = Ink.Secondary) }
            }
        }
    }
}

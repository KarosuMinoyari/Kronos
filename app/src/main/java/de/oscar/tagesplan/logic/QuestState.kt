package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.Quest
import java.time.LocalDate

/**
 * Punktestand (die Währung) und die am Tag [day] erledigten Quest-IDs.
 * An einem neuen Tag gelten alle Quests wieder als offen; Punkte bleiben.
 */
data class QuestState(
    val points: Int = 0,
    val day: LocalDate? = null,
    val done: Set<String> = emptySet(),
) {
    fun doneOn(today: LocalDate): Set<String> = if (day == today) done else emptySet()

    /** Abhaken gibt Punkte, erneutes Antippen am selben Tag nimmt sie zurück. */
    fun toggle(quest: Quest, today: LocalDate): QuestState {
        val doneToday = doneOn(today)
        return if (quest.id in doneToday) {
            QuestState(points - quest.points, today, doneToday - quest.id)
        } else {
            QuestState(points + quest.points, today, doneToday + quest.id)
        }
    }
}

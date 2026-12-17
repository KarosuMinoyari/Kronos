/*
 * Punkte, Abhaken und Tageswechsel.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.WakeRules.isAutoScored
import java.time.LocalDate
import java.time.LocalTime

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

/** Punkte, Abhaken und Tageswechsel. */
object QuestRules {
    /**
     * Ein Block als Quest für „Erledigt“: gleiche Punkte-Logik wie Extra-Quests (einmal pro Tag, Rücknahme, Tageswechsel).
     * ID aus Startzeit und Name; wird der Block im Plan geändert, gilt er als neuer, offener Block.
     */
    fun blockQuest(block: PlanBlock) = Quest("block:${formatClock(block.start)}:${block.title}", block.title, block.points)

    /** Blöcke mit Punkten, die heute schon begonnen haben (laufend oder vorbei), in Tagesreihenfolge. Aufstehen und Schlafen zählen automatisch (Wecker). */
    fun blocksToConfirm(plan: List<PlanBlock>, now: LocalTime): List<PlanBlock> =
        plan.sortedBy { it.start }.filter { it.points > 0 && it.start <= now && !isAutoScored(it) }
}

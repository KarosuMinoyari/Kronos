package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.Quest
import java.time.LocalDate
import java.time.LocalTime

/**
 * Punkte P (die Währung), XP über alle Saisons ([xp]), die am Tag [day] erledigten Quest-IDs und das Protokoll aller
 * Gutschriften ([awards], die letzten [AWARD_KEEP_DAYS] Tage). An einem neuen Tag gelten alle Quests wieder als offen.
 */
data class QuestState(
    val points: Int = 0,
    val day: LocalDate? = null,
    val done: Set<String> = emptySet(),
    val xp: Int = 0,
    val awards: List<Award> = emptyList(),
) {
    fun doneOn(today: LocalDate): Set<String> = if (day == today) done else emptySet()

    /** Abhaken gibt XP und Punkte, erneutes Antippen am selben Tag nimmt genau das Gezahlte zurück. */
    fun toggle(quest: Quest, today: LocalDate): QuestState =
        if (quest.id in doneOn(today)) unpay(quest, today) else pay(quest, today)

    /** Gezahlt würde jetzt: volle XP von [quest], höchstens das freie Budget seiner Art. */
    fun payable(quest: Quest, today: LocalDate): Int = quest.points.coerceAtLeast(0).coerceAtMost(budgetLeft(awards, quest.kind, today))

    /** Am [today] für [id] gezahlt (Basis, ohne Rückenwind), null = nichts. */
    fun paid(id: String, today: LocalDate): Int? = awards.lastOrNull { it.id == id && it.day == today }?.base

    /** Gutschrift: Basis = [payable], dazu Rückenwind (gleich viel, solange vorhanden; nur XP). */
    fun pay(quest: Quest, today: LocalDate): QuestState {
        val base = payable(quest, today)
        val bonus = minOf(base, catchUpLeft(awards, today))
        val award = Award(quest.id, today, quest.kind, base, bonus)
        return copy(
            points = points + base,
            xp = xp + award.total,
            day = today,
            done = doneOn(today) + quest.id,
            awards = (awards + award).trimmed(today),
        )
    }

    /**
     * Rücknahme: genau die letzte Gutschrift mit dieser ID (auch von einem früheren Tag, z. B. längere Aufgaben).
     * Ohne Eintrag (vor 1.46.0 abgehakt) wie früher die vollen Punkte, keine XP.
     */
    fun unpay(quest: Quest, today: LocalDate): QuestState {
        val doneToday = doneOn(today) - quest.id
        val award = awards.lastOrNull { it.id == quest.id }
            ?: return copy(points = points - quest.points, day = today, done = doneToday)
        return copy(
            points = points - award.base,
            xp = xp - award.total,
            day = today,
            done = doneToday,
            awards = awards - award,
        )
    }
}

/**
 * Ein Block als eigene Aufgabe für „Erledigt“: XP nach seiner Stufe ([TaskLevel.forPoints]), zählt zum Tagesbudget.
 * ID aus Startzeit und Name (wie bisher, damit der Verlauf stimmt); umbenennen bringt höchstens das Budget, nie mehr.
 */
fun blockQuest(block: PlanBlock) =
    Quest("block:${formatClock(block.start)}:${block.title}", block.title, TaskLevel.forPoints(block.points)?.xp ?: 0, kind = XpKind.Own)

/** Blöcke mit Punkten, die heute schon begonnen haben (laufend oder vorbei), in Tagesreihenfolge. Aufstehen und Schlafen zählen automatisch (Wecker). */
fun blocksToConfirm(plan: List<PlanBlock>, now: LocalTime): List<PlanBlock> =
    plan.sortedBy { it.start }.filter { it.points > 0 && it.start <= now && !isAutoScored(it) }

/*
 * Punkte, XP, Abhaken und Tageswechsel. Gutschriften landen im Protokoll aus Xp.kt, gespeichert vom QuestStore;
 * To-dos (TodoState.kt), Mahlzeiten, Wecker und Shop rechnen alle über [QuestState].
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.TaskRules.levelForPoints
import de.oscar.tagesplan.global.logik.XpRules.trimmed
import de.oscar.tagesplan.global.logik.XpRules.catchUpLeft
import de.oscar.tagesplan.global.logik.XpRules.budgetLeft
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.WakeRules.isAutoScored
import java.time.LocalDate
import java.time.LocalTime

/**
 * Punktestand (die Währung), XP und die am Tag [day] erledigten Quest-IDs.
 * An einem neuen Tag gelten alle Quests wieder als offen; Punkte und XP bleiben.
 *
 * @property points Punkte
 * @property day betroffener Tag
 * @property done IDs der erledigten Quests
 * @property xp XP über alle Saisons
 * @property awards Protokoll der letzten Gutschriften
 */
data class QuestState(
    val points: Int = 0,
    val day: LocalDate? = null,
    val done: Set<String> = emptySet(),
    val xp: Int = 0,
    val awards: List<Award> = emptyList(),
) {
    /**
     * Heute erledigte Quests.
     *
     * @param today heutiges Datum
     * @return IDs, an einem neuen Tag leer
     */
    fun doneOn(today: LocalDate): Set<String> = if (day == today) done else emptySet()

    /**
     * Abhaken gibt XP und Punkte, erneutes Antippen am selben Tag nimmt genau das Gezahlte zurück.
     *
     * @param quest Quest
     * @param today heutiges Datum
     * @return neuer Stand
     */
    fun toggle(quest: Quest, today: LocalDate): QuestState =
        if (quest.id in doneOn(today)) unpay(quest, today) else pay(quest, today)

    /**
     * Was jetzt gezahlt würde: volle XP, höchstens das freie Budget.
     *
     * @param quest Quest
     * @param today heutiges Datum
     * @return XP (= Punkte)
     */
    fun payable(quest: Quest, today: LocalDate): Int = quest.points.coerceAtLeast(0).coerceAtMost(budgetLeft(awards, quest.kind, today))

    /**
     * Heute für [id] gezahlt (ohne Rückenwind).
     *
     * @param id ID der Quest
     * @param today heutiges Datum
     * @return XP, null = nichts gezahlt
     */
    fun paid(id: String, today: LocalDate): Int? = awards.lastOrNull { it.id == id && it.day == today }?.base

    /**
     * Gutschrift über [payable], dazu gleich viel Rückenwind (nur XP), solange vorhanden.
     *
     * @param quest Quest
     * @param today heutiges Datum
     * @return neuer Stand
     */
    fun pay(quest: Quest, today: LocalDate): QuestState {
        val base = payable(quest, today)
        val award = Award(quest.id, today, quest.kind, base, minOf(base, catchUpLeft(awards, today)))
        return copy(
            points = points + base,
            day = today,
            done = doneOn(today) + quest.id,
            xp = xp + award.total,
            awards = trimmed(awards + award, today),
        )
    }

    /**
     * Rücknahme der letzten Gutschrift dieser ID, auch von einem früheren Tag (längere Aufgaben). Ohne Eintrag
     * (vor dem XP-System abgehakt) gehen nur die damaligen Punkte zurück, keine XP.
     *
     * @param quest Quest
     * @param today heutiges Datum
     * @return neuer Stand
     */
    fun unpay(quest: Quest, today: LocalDate): QuestState {
        val doneToday = doneOn(today) - quest.id
        val award = awards.lastOrNull { it.id == quest.id }
            ?: return copy(points = points - quest.refund, day = today, done = doneToday)
        return copy(points = points - award.base, day = today, done = doneToday, xp = xp - award.total, awards = awards - award)
    }
}

/** Punkte, Abhaken und Tageswechsel. */
object QuestRules {
    /**
     * Ein Block als eigene Aufgabe für „Erledigt“: XP nach Stufe seiner Punkte, zählt zum Tagesbudget.
     * ID aus Startzeit und Name; wird der Block im Plan geändert, gilt er als neuer, offener Block.
     *
     * @param block Block des Tagesplans
     * @return Quest mit ID aus Startzeit und Name
     */
    fun blockQuest(block: PlanBlock) = Quest(
        "block:${formatClock(block.start)}:${block.title}", block.title, levelForPoints(block.points)?.xp ?: 0,
        kind = XpKind.Own, refund = block.points,
    )

    /**
     * Blöcke mit Punkten, die heute schon begonnen haben (laufend oder vorbei), in Tagesreihenfolge. Aufstehen und Schlafen zählen automatisch (Wecker).
     *
     * @param plan Blöcke des Tagesplans
     * @param now aktueller Zeitpunkt
     * @return Blöcke, die abgehakt werden können
     */
    fun blocksToConfirm(plan: List<PlanBlock>, now: LocalTime): List<PlanBlock> =
        plan.sortedBy { it.start }.filter { it.points > 0 && it.start <= now && !isAutoScored(it) }
}

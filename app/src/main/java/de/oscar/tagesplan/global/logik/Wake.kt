/*
 * Aufsteh- und Schlafregeln samt Punkten.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import de.oscar.tagesplan.global.logik.WakeRules.sleepPoints
import de.oscar.tagesplan.global.logik.WakeRules.wakePoints
import java.time.Duration
import java.time.LocalDateTime

/**
 * Ein Zeitraum, in dem der Bildschirm an war. Gespeichert werden nur diese Zeiten, keine Inhalte.
 *
 * @property on Zeitpunkt „Bildschirm an“
 * @property off Zeitpunkt „Bildschirm aus“
 */
data class ScreenSession(val on: LocalDateTime, val off: LocalDateTime)

/**
 * Ergebnis des Morgens, gutgeschrieben beim ersten Tippen auf „Aufstehen“.
 *
 * @property wakePoints Punkte fürs Aufstehen
 * @property sleepPoints Punkte für den Schlaf
 * @property screenMinutes Minuten mit eingeschaltetem Bildschirm
 * @property minutesLate Minuten nach der Weckzeit
 */
data class MorningScore(val wakePoints: Int, val sleepPoints: Int, val screenMinutes: Long, val minutesLate: Long)

/** Aufsteh- und Schlafregeln samt Punkten. */
object WakeRules {
    // Zentrale Grenzen für Wecker, Aufsteh-Punkte und Schlaf-Wertung.
    const val WAKE_TITLE = "Aufstehen"

    const val SLEEP_TITLE = "Schlafen"

    /** Bis so viele Minuten nach der Weckzeit gibt es alle Punkte fürs Aufstehen … */
    const val WAKE_FULL_MINUTES = 15L

    /** … bis so viele die Hälfte, danach keine. */
    const val WAKE_HALF_MINUTES = 30L

    /** Abstand der Wiederholungen, bis Frühstück abgehakt ist. */
    const val SNOOZE_MINUTES = 5L

    /** So lange klingelt es höchstens am Stück, dann kommt die nächste Wiederholung. */
    const val RING_MINUTES = 5L

    /** Sicherheitsgrenze: so lange nach der Weckzeit wird höchstens wiederholt. */
    const val REPEAT_LIMIT_MINUTES = 120L

    /** Bildschirm bis so lange am Stück an (Uhrzeit prüfen) zählt in der Schlafzeit nicht. */
    const val SLEEP_TOLERANCE_SECONDS = 60L

    /** Ab so vielen Minuten Bildschirmzeit in der Schlafzeit gibt es 0 Punkte; davor zieht jede Minute anteilig ab. */
    const val SLEEP_ZERO_MINUTES = 60L

    /**
     * Blöcke, deren Punkte automatisch vergeben werden (Wecker, Schlaf); sie bekommen keinen „Erledigt“-Knopf.
     *
     * @param block Block des Tagesplans
     * @return true für Aufstehen und Schlafen
     */
    fun isAutoScored(block: PlanBlock) = block.isTitled(WAKE_TITLE) || block.isTitled(SLEEP_TITLE)

    /**
     * Sucht den Aufsteh-Block.
     *
     * @param plan Blöcke des Tagesplans
     * @return Block oder null
     */
    fun wakeBlock(plan: List<PlanBlock>): PlanBlock? = plan.firstOrNull { it.isTitled(WAKE_TITLE) }

    /**
     * Nächste Weckzeit nach [now]: Beginn des Blocks „Aufstehen“, heute oder morgen. null = kein solcher Block.
     *
     * @param plan Blöcke des Tagesplans
     * @param now aktueller Zeitpunkt
     * @return Zeitpunkt oder null
     */
    fun nextWakeTime(plan: List<PlanBlock>, now: LocalDateTime): LocalDateTime? {
        val block = wakeBlock(plan) ?: return null
        val today = now.toLocalDate().atTime(block.start)
        return if (today.isAfter(now)) today else today.plusDays(1)
    }

    /**
     * Punkte fürs Aufstehen: alle bis [WAKE_FULL_MINUTES] nach [wake], die Hälfte bis [WAKE_HALF_MINUTES], danach 0.
     *
     * @param points Punkte
     * @param wake Weckzeit
     * @param tapped Zeitpunkt des Antippens
     * @return Punkte
     */
    fun wakePoints(points: Int, wake: LocalDateTime, tapped: LocalDateTime): Int {
        val late = Duration.between(wake, tapped)
        return when {
            late <= Duration.ofMinutes(WAKE_FULL_MINUTES) -> points
            late <= Duration.ofMinutes(WAKE_HALF_MINUTES) -> points / 2
            else -> 0
        }
    }

    /**
     * Die letzte Schlafzeit, die vor [now] begonnen hat: Beginn bis Ende des Blocks „Schlafen“. null = kein solcher Block.
     *
     * @param plan Blöcke des Tagesplans
     * @param now aktueller Zeitpunkt
     * @return Beginn und Ende oder null
     */
    fun lastSleepWindow(plan: List<PlanBlock>, now: LocalDateTime): Pair<LocalDateTime, LocalDateTime>? {
        val sorted = plan.sortedBy { it.start }
        val index = sorted.indexOfFirst { it.isTitled(SLEEP_TITLE) }
        if (index < 0) return null
        val block = sorted[index]
        val next = sorted[(index + 1) % sorted.size]
        val minutes = ((minuteOf(next.start) - minuteOf(block.start)) % DAY_MINUTES + DAY_MINUTES) % DAY_MINUTES
        val length = Duration.ofMinutes((if (minutes == 0) DAY_MINUTES else minutes).toLong())
        var start = now.toLocalDate().atTime(block.start)
        if (start.isAfter(now)) start = start.minusDays(1)
        return start to start.plus(length)
    }

    /**
     * Gezählte Bildschirmzeit zwischen [from] und [to]: Sitzungen bis [SLEEP_TOLERANCE_SECONDS] zählen nicht.
     *
     * @param sessions Zeiträume mit eingeschaltetem Bildschirm
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     * @return Sekunden
     */
    fun countedScreenSeconds(sessions: List<ScreenSession>, from: LocalDateTime, to: LocalDateTime): Long =
        sessions.sumOf { s ->
            if (Duration.between(s.on, s.off).seconds <= SLEEP_TOLERANCE_SECONDS) return@sumOf 0L
            val a = maxOf(s.on, from)
            val b = minOf(s.off, to)
            Duration.between(a, b).seconds.coerceAtLeast(0)
        }

    /**
     * Schlaf-Punkte: jede angefangene Minute zieht 1/[SLEEP_ZERO_MINUTES] ab, ab [SLEEP_ZERO_MINUTES] Minuten 0.
     *
     * @param points Punkte
     * @param screenSeconds gezählte Bildschirmzeit in Sekunden
     * @return Punkte
     */
    fun sleepPoints(points: Int, screenSeconds: Long): Int {
        val minutes = (screenSeconds + 59) / 60
        return if (minutes >= SLEEP_ZERO_MINUTES) 0 else (points * (SLEEP_ZERO_MINUTES - minutes) / SLEEP_ZERO_MINUTES).toInt()
    }

    /**
     * Wertet den Morgen aus: Aufsteh-Punkte nach Verspätung, Schlaf-Punkte nach Bildschirmzeit in der letzten Schlafzeit.
     *
     * @param plan Blöcke des Tagesplans
     * @param sessions Zeiträume mit eingeschaltetem Bildschirm
     * @param wake Weckzeit
     * @param tapped Zeitpunkt des Antippens
     * @return Ergebnis des Morgens
     */
    fun scoreMorning(plan: List<PlanBlock>, sessions: List<ScreenSession>, wake: LocalDateTime, tapped: LocalDateTime): MorningScore {
        val wakePts = wakeBlock(plan)?.let { wakePoints(it.points, wake, tapped) } ?: 0
        val sleepBlock = plan.firstOrNull { it.isTitled(SLEEP_TITLE) }
        val window = lastSleepWindow(plan, tapped)
        val seconds = window?.let { (from, to) -> countedScreenSeconds(sessions, from, minOf(to, tapped)) } ?: 0
        val sleepPts = if (sleepBlock == null) 0 else sleepPoints(sleepBlock.points, seconds)
        return MorningScore(wakePts, sleepPts, (seconds + 59) / 60, Duration.between(wake, tapped).toMinutes().coerceAtLeast(0))
    }

    // Am Namensanfang erkannt: „Aufstehen und Frühstück“ ist der Aufsteh-Block.
    /**
     * Ob der Blockname mit [title] beginnt.
     *
     * @param title Titel
     * @return true bei Treffer
     */
    private fun PlanBlock.isTitled(title: String) = this.title.trim().startsWith(title, ignoreCase = true)
}

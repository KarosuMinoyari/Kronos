/*
 * Aufsteh- und Schlafregeln samt Punkten.
 */
package de.oscar.tagesplan.global.logik

import java.time.LocalDate
import de.oscar.tagesplan.global.daten.PlanBlock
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
 * Schlafzeit eines Datums.
 *
 * @property from Beginn
 * @property to Ende
 * @property block Block „Schlafen“, null = keiner (Ersatz-Nacht)
 */
data class SleepSpan(val from: LocalDateTime, val to: LocalDateTime, val block: PlanBlock?)

/** Plan je Datum (Wochentag, einzelnes Datum, Vorlage, Abend-Wahl); `{ plan }` = jeden Tag derselbe Plan. */
typealias DayPlans = (LocalDate) -> List<PlanBlock>

/**
 * Ergebnis des Morgens, gutgeschrieben beim ersten Tippen auf „Aufstehen“.
 *
 * @property wakePoints Punkte fürs Aufstehen
 * @property sleepPoints Punkte für den Schlaf
 * @property screenMinutes Minuten mit eingeschaltetem Bildschirm, null = in der Nacht kein Block „Schlafen“
 * @property minutesLate Minuten nach der Weckzeit
 */
data class MorningScore(val wakePoints: Int, val sleepPoints: Int, val screenMinutes: Long?, val minutesLate: Long)

/** Aufsteh- und Schlafregeln samt Punkten. */
object WakeRules {
    // Zentrale Grenzen für Wecker, Aufsteh-Punkte und Schlaf-Wertung.
    const val WAKE_TITLE = "Aufstehen"

    /** Ein Block, dessen Name so beginnt, ist der Schlafblock */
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

    /** So weit sucht der Wecker die nächste Weckzeit (länger als der längste Zeitraum unter „daten“, z. B. Ferien). */
    const val WAKE_LOOKAHEAD_DAYS = 400L

    /** Größte Verschiebung der Weckzeit gegenüber dem Block „Aufstehen“ in Minuten (nach vorn und nach hinten). */
    const val WAKE_OFFSET_MAX = 120

    /** So lange vor dem Block „Schlafen“ erscheint auf Heute das Drehrad für die Weckzeit des nächsten Morgens. */
    const val WHEEL_LEAD_MINUTES = 60L

    /**
     * Ob das Drehrad für die Weckzeit gezeigt wird: von [WHEEL_LEAD_MINUTES] vor dem Block „Schlafen“ bis zur Weckzeit
     * (Block „Aufstehen“), auch über Mitternacht. Ohne einen der beiden Blöcke nie.
     *
     * @param plan Blöcke des Tagesplans
     * @param now aktuelle Uhrzeit
     * @return true, wenn das Drehrad da sein soll
     */
    fun wheelVisible(plan: List<PlanBlock>, now: java.time.LocalTime): Boolean {
        val sleep = plan.firstOrNull { it.isTitled(SLEEP_TITLE) } ?: return false
        val wake = wakeBlock(plan) ?: return false
        val from = sleep.start.minusMinutes(WHEEL_LEAD_MINUTES)
        val to = wake.start
        return when {
            from == to -> false
            from < to -> now >= from && now < to
            else -> now >= from || now < to
        }
    }

    /**
     * Weckzeit eines Tages: Beginn des Blocks „Aufstehen“ plus Verschiebung. Gilt für diesen Tag eine einmalige
     * Weckzeit ([override], am Abend vorher eingestellt), ersetzt sie die Standard-Weckzeit; für jeden anderen Tag nicht.
     *
     * @param date Tag des Blocks
     * @param block Block „Aufstehen“
     * @param offsetMinutes Verschiebung in Minuten (negativ = früher)
     * @param override einmalige Weckzeit samt Datum, null = keine
     * @return Weckzeit
     */
    fun wakeTimeOf(date: LocalDate, block: PlanBlock, offsetMinutes: Int, override: LocalDateTime? = null): LocalDateTime =
        override?.takeIf { it.toLocalDate() == date }
            ?: date.atTime(block.start).plusMinutes(offsetMinutes.coerceIn(-WAKE_OFFSET_MAX, WAKE_OFFSET_MAX).toLong())

    /**
     * Nächste Weckzeit nach [now]: Beginn des Blocks „Aufstehen“ im Plan des jeweiligen Tages, um [offsetMinutes] verschoben.
     *
     * @param plans Plan je Datum
     * @param now aktueller Zeitpunkt
     * @param offsetMinutes Verschiebung gegenüber dem Block in Minuten (negativ = früher), Standard 0
     * @param override einmalige Weckzeit für einen Tag (siehe [wakeTimeOf]), Standard keine
     * @return Weckzeit, null = an keinem Tag ein solcher Block
     */
    fun nextWakeTime(plans: DayPlans, now: LocalDateTime, offsetMinutes: Int = 0, override: LocalDateTime? = null): LocalDateTime? =
        (-1L..WAKE_LOOKAHEAD_DAYS).firstNotNullOfOrNull { offset ->
            val date = now.toLocalDate().plusDays(offset)
            wakeBlock(plans(date))?.let { wakeTimeOf(date, it, offsetMinutes, override) }?.takeIf { it.isAfter(now) }
        }

    /**
     * Nächste Weckzeit bei jeden Tag gleichem Plan.
     *
     * @param plan Blöcke des Tagesplans
     * @param now aktueller Zeitpunkt
     * @return Weckzeit oder null
     */
    fun nextWakeTime(plan: List<PlanBlock>, now: LocalDateTime): LocalDateTime? = nextWakeTime({ plan }, now)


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
     * Schlafzeit, die an [date] beginnt: Block „Schlafen“ im Plan dieses Datums bis zum nächsten Block. Ist er der letzte,
     * endet sie beim ersten Block des Folgetags (dessen Plan, z. B. Wochenende mit späterem Aufstehen).
     *
     * @param plans Plan je Datum
     * @param date Datum
     * @return Schlafzeit, null = kein Block „Schlafen“
     */
    fun sleepSpanOn(plans: DayPlans, date: LocalDate): SleepSpan? {
        val sorted = plans(date).sortedBy { it.start }
        val index = sorted.indexOfFirst { it.isTitled(SLEEP_TITLE) }
        if (index < 0) return null
        val block = sorted[index]
        val from = date.atTime(block.start)
        val to = sorted.getOrNull(index + 1)?.let { date.atTime(it.start) }
            ?: plans(date.plusDays(1)).minByOrNull { it.start }?.let { date.plusDays(1).atTime(it.start) }
        // Ohne brauchbares Ende (leerer Folgetag, gleiche Uhrzeit) gelten 24 Stunden.
        return SleepSpan(from, to?.takeIf { it.isAfter(from) } ?: from.plusDays(1), block)
    }

    /**
     * Letzte Schlafzeit, die bis [now] begonnen hat (heute oder an den zwei Tagen davor).
     *
     * @param plans Plan je Datum
     * @param now aktueller Zeitpunkt
     * @param fallback Ersatz für Tage ohne Block „Schlafen“
     * @return Schlafzeit oder null
     */
    fun lastSleepSpan(plans: DayPlans, now: LocalDateTime, fallback: (LocalDate) -> SleepSpan? = { null }): SleepSpan? =
        (0L..2L).mapNotNull { back -> now.toLocalDate().minusDays(back).let { sleepSpanOn(plans, it) ?: fallback(it) } }
            .filter { !it.from.isAfter(now) }
            .maxByOrNull { it.from }

    /**
     * Beginn und Ende der letzten Schlafzeit.
     *
     * @param plans Plan je Datum
     * @param now aktueller Zeitpunkt
     * @return Beginn und Ende oder null
     */
    fun lastSleepWindow(plans: DayPlans, now: LocalDateTime): Pair<LocalDateTime, LocalDateTime>? =
        lastSleepSpan(plans, now)?.let { it.from to it.to }

    /**
     * Letzte Schlafzeit bei jeden Tag gleichem Plan.
     *
     * @param plan Blöcke des Tagesplans
     * @param now aktueller Zeitpunkt
     * @return Beginn und Ende oder null
     */
    fun lastSleepWindow(plan: List<PlanBlock>, now: LocalDateTime) = lastSleepWindow({ plan }, now)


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
     * @param templates Vorlage je Datum (Block „Aufstehen“ am Tag von [wake])
     * @param days Plan je Datum mit Terminen und Abend-Wahl (Block „Schlafen“)
     * @param sessions Zeiträume mit eingeschaltetem Bildschirm
     * @param wake Weckzeit
     * @param tapped Zeitpunkt des Antippens
     * @return Ergebnis des Morgens
     */
    fun scoreMorning(templates: DayPlans, days: DayPlans, sessions: List<ScreenSession>, wake: LocalDateTime, tapped: LocalDateTime): MorningScore {
        val wakePts = wakeBlock(templates(wake.toLocalDate()))?.let { wakePoints(it.points, wake, tapped) } ?: 0
        val span = lastSleepSpan(days, tapped)
        val seconds = span?.let { countedScreenSeconds(sessions, it.from, minOf(it.to, tapped)) }
        val sleepPts = span?.block?.let { sleepPoints(it.points, seconds ?: 0) } ?: 0
        return MorningScore(wakePts, sleepPts, seconds?.let { (it + 59) / 60 }, Duration.between(wake, tapped).toMinutes().coerceAtLeast(0))
    }

    /**
     * Morgen-Wertung bei jeden Tag gleichem Plan.
     *
     * @param plan Blöcke des Tagesplans
     * @param sessions Zeiträume mit eingeschaltetem Bildschirm
     * @param wake Weckzeit
     * @param tapped Zeitpunkt des Antippens
     * @return Ergebnis des Morgens
     */
    fun scoreMorning(plan: List<PlanBlock>, sessions: List<ScreenSession>, wake: LocalDateTime, tapped: LocalDateTime): MorningScore =
        scoreMorning({ plan }, { plan }, sessions, wake, tapped)


    // Am Namensanfang erkannt: „Aufstehen und Frühstück“ ist der Aufsteh-Block.
    /**
     * Ob der Blockname mit [title] beginnt.
     *
     * @param title Titel
     * @return true bei Treffer
     */
    private fun PlanBlock.isTitled(title: String) = this.title.trim().startsWith(title, ignoreCase = true)
}

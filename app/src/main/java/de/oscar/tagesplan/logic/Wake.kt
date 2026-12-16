package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.PlanBlock
import java.time.Duration
import java.time.LocalDate
import java.time.LocalDateTime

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

// Am Namensanfang erkannt: „Aufstehen und Frühstück“ ist der Aufsteh-Block.
private fun PlanBlock.isTitled(title: String) = this.title.trim().startsWith(title, ignoreCase = true)

/** Blöcke, deren Punkte automatisch vergeben werden (Wecker, Schlaf); sie bekommen keinen „Erledigt“-Knopf. */
fun isAutoScored(block: PlanBlock) = block.isTitled(WAKE_TITLE) || block.isTitled(SLEEP_TITLE)

fun wakeBlock(plan: List<PlanBlock>): PlanBlock? = plan.firstOrNull { it.isTitled(WAKE_TITLE) }

/** Plan je Datum (Wochentag, einzelnes Datum, Vorlage, Abend-Wahl); `{ plan }` = jeden Tag derselbe Plan. */
typealias DayPlans = (LocalDate) -> List<PlanBlock>

/** So weit sucht der Wecker die nächste Weckzeit (länger als der längste Zeitraum unter „daten“, z. B. Ferien ohne Aufstehen). */
const val WAKE_LOOKAHEAD_DAYS = 400L

/** Nächste Weckzeit nach [now]: Beginn des Blocks „Aufstehen“ im Plan des jeweiligen Tages. null = an keinem Tag ein solcher Block. */
fun nextWakeTime(plans: DayPlans, now: LocalDateTime): LocalDateTime? =
    (0L..WAKE_LOOKAHEAD_DAYS).firstNotNullOfOrNull { offset ->
        val date = now.toLocalDate().plusDays(offset)
        wakeBlock(plans(date))?.let { date.atTime(it.start) }?.takeIf { it.isAfter(now) }
    }

/** Nächste Weckzeit nach [now] bei jeden Tag gleichem [plan]. */
fun nextWakeTime(plan: List<PlanBlock>, now: LocalDateTime): LocalDateTime? = nextWakeTime({ plan }, now)

/** Punkte fürs Aufstehen: alle bis [WAKE_FULL_MINUTES] nach [wake], die Hälfte bis [WAKE_HALF_MINUTES], danach 0. */
fun wakePoints(points: Int, wake: LocalDateTime, tapped: LocalDateTime): Int {
    val late = Duration.between(wake, tapped)
    return when {
        late <= Duration.ofMinutes(WAKE_FULL_MINUTES) -> points
        late <= Duration.ofMinutes(WAKE_HALF_MINUTES) -> points / 2
        else -> 0
    }
}

/** Ein Zeitraum, in dem der Bildschirm an war. Gespeichert werden nur diese Zeiten, keine Inhalte. */
data class ScreenSession(val on: LocalDateTime, val off: LocalDateTime)

/** Schlafzeit eines Datums: [from] bis [to], [block] = Block „Schlafen“ (null = keiner, Ersatz-Nacht). */
data class SleepSpan(val from: LocalDateTime, val to: LocalDateTime, val block: PlanBlock?)

/**
 * Schlafzeit, die an [date] beginnt: Block „Schlafen“ im Plan dieses Datums bis zum nächsten Block. Ist er der letzte
 * Block, endet sie beim ersten Block des Folgetags (dessen Plan, z. B. Wochenende mit späterem Aufstehen). null = kein solcher Block.
 */
fun sleepSpanOn(plans: DayPlans, date: LocalDate): SleepSpan? {
    val sorted = plans(date).sortedBy { it.start }
    val index = sorted.indexOfFirst { it.isTitled(SLEEP_TITLE) }
    if (index < 0) return null
    val block = sorted[index]
    val from = date.atTime(block.start)
    val to = sorted.getOrNull(index + 1)?.let { date.atTime(it.start) }
        ?: plans(date.plusDays(1)).minByOrNull { it.start }?.let { date.plusDays(1).atTime(it.start) }
    return SleepSpan(from, to?.takeIf { it.isAfter(from) } ?: from.plusDays(1), block)
}

/** Letzte Schlafzeit, die bis [now] begonnen hat (heute oder an den zwei Tagen davor); [fallback] für Tage ohne Block „Schlafen“. */
fun lastSleepSpan(plans: DayPlans, now: LocalDateTime, fallback: (LocalDate) -> SleepSpan? = { null }): SleepSpan? =
    (0L..2L).mapNotNull { back -> now.toLocalDate().minusDays(back).let { sleepSpanOn(plans, it) ?: fallback(it) } }
        .filter { !it.from.isAfter(now) }
        .maxByOrNull { it.from }

/** Die letzte Schlafzeit, die vor [now] begonnen hat: Beginn bis Ende des Blocks „Schlafen“. null = kein solcher Block. */
fun lastSleepWindow(plans: DayPlans, now: LocalDateTime): Pair<LocalDateTime, LocalDateTime>? =
    lastSleepSpan(plans, now)?.let { it.from to it.to }

fun lastSleepWindow(plan: List<PlanBlock>, now: LocalDateTime) = lastSleepWindow({ plan }, now)

/** Gezählte Bildschirmzeit zwischen [from] und [to]: Sitzungen bis [SLEEP_TOLERANCE_SECONDS] zählen nicht. */
fun countedScreenSeconds(sessions: List<ScreenSession>, from: LocalDateTime, to: LocalDateTime): Long =
    sessions.sumOf { s ->
        if (Duration.between(s.on, s.off).seconds <= SLEEP_TOLERANCE_SECONDS) return@sumOf 0L
        val a = maxOf(s.on, from)
        val b = minOf(s.off, to)
        Duration.between(a, b).seconds.coerceAtLeast(0)
    }

/** Schlaf-Punkte: jede angefangene Minute zieht 1/[SLEEP_ZERO_MINUTES] ab, ab [SLEEP_ZERO_MINUTES] Minuten 0. */
fun sleepPoints(points: Int, screenSeconds: Long): Int {
    val minutes = (screenSeconds + 59) / 60
    return if (minutes >= SLEEP_ZERO_MINUTES) 0 else (points * (SLEEP_ZERO_MINUTES - minutes) / SLEEP_ZERO_MINUTES).toInt()
}

/** Ergebnis des Morgens, gutgeschrieben beim ersten Tippen auf „Aufstehen“. [screenMinutes] null = in der Nacht kein Block „Schlafen“. */
data class MorningScore(val wakePoints: Int, val sleepPoints: Int, val screenMinutes: Long?, val minutesLate: Long)

/**
 * Wertet den Morgen aus: Aufsteh-Punkte nach Verspätung (Block „Aufstehen“ aus [templates] am Tag von [wake]),
 * Schlaf-Punkte nach Bildschirmzeit in der letzten Schlafzeit (Block „Schlafen“ aus [days], also mit Terminen und Abend-Wahl).
 */
fun scoreMorning(templates: DayPlans, days: DayPlans, sessions: List<ScreenSession>, wake: LocalDateTime, tapped: LocalDateTime): MorningScore {
    val wakePts = wakeBlock(templates(wake.toLocalDate()))?.let { wakePoints(it.points, wake, tapped) } ?: 0
    val span = lastSleepSpan(days, tapped)
    val seconds = span?.let { countedScreenSeconds(sessions, it.from, minOf(it.to, tapped)) }
    val sleepPts = span?.block?.let { sleepPoints(it.points, seconds ?: 0) } ?: 0
    return MorningScore(wakePts, sleepPts, seconds?.let { (it + 59) / 60 }, Duration.between(wake, tapped).toMinutes().coerceAtLeast(0))
}

/** Morgen-Wertung bei jeden Tag gleichem [plan]. */
fun scoreMorning(plan: List<PlanBlock>, sessions: List<ScreenSession>, wake: LocalDateTime, tapped: LocalDateTime): MorningScore =
    scoreMorning({ plan }, { plan }, sessions, wake, tapped)

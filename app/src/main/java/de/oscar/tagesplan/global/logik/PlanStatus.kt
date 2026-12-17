/*
 * Was gerade dran ist, Restzeit und Zeitformate.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter

/**
 * Zustand des Plans zu einem Zeitpunkt.
 *
 * @property remaining Zeit bis zum Ende des aktuellen Blocks (immer > 0).
 * @property progress bereits vergangener Anteil des aktuellen Blocks, von 0 bis 1.
 * @property next nächster Block; seine Startzeit ist [PlanBlock.start].
 *
 * @property current laufender Block
 */
data class PlanStatus(
    val current: PlanBlock,
    val remaining: Duration,
    val progress: Float,
    val next: PlanBlock,
)

/**
 * Ein Stück des Tages von 00:00 bis 24:00, in Sekunden seit Mitternacht.
 *
 * @property block Block des Tagesplans
 * @property startSec Beginn in Sekunden seit Mitternacht
 * @property endSec Ende in Sekunden seit Mitternacht
 */
data class DaySegment(val block: PlanBlock, val startSec: Int, val endSec: Int)

/** Was gerade dran ist, Restzeit und Zeitformate. */
object PlanClock {
    /** Sekunden eines Tages */
    private const val SECONDS_PER_DAY = 24 * 60 * 60

    /** Uhrzeit als „HH:mm“ */
    private val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

    /**
     * Bestimmt den aktuellen und den nächsten Block für die Uhrzeit [now].
     * Jeder Block läuft bis zum Start des nächsten; der letzte Block des Tages
     * läuft über Mitternacht bis zum ersten Block. Sekundengenau, Nanosekunden
     * werden ignoriert.
     *
     * @param now aktueller Zeitpunkt
     * @param plan Blöcke des Tagesplans
     * @return aktueller und nächster Block mit Restzeit
     */
    fun planStatusAt(now: LocalTime, plan: List<PlanBlock>): PlanStatus {
        require(plan.isNotEmpty()) { "Der Plan braucht mindestens einen Block." }
        val blocks = plan.sortedBy { it.start }
        require(blocks.zipWithNext().none { (a, b) -> a.start == b.start }) {
            "Zwei Blöcke haben dieselbe Startzeit."
        }

        val nowSec = now.toSecondOfDay()
        // Letzter Block, der schon begonnen hat; vor dem ersten Block des Tages
        // läuft noch der letzte Block vom Vortag.
        val index = blocks.indexOfLast { it.start.toSecondOfDay() <= nowSec }
            .let { if (it == -1) blocks.lastIndex else it }

        val current = blocks[index]
        val next = blocks[(index + 1) % blocks.size]

        val startSec = current.start.toSecondOfDay()
        val length = Math.floorMod(next.start.toSecondOfDay() - startSec, SECONDS_PER_DAY)
            .let { if (it == 0) SECONDS_PER_DAY else it } // nur ein Block: 24 Stunden
        val elapsed = Math.floorMod(nowSec - startSec, SECONDS_PER_DAY)

        return PlanStatus(
            current = current,
            remaining = Duration.ofSeconds((length - elapsed).toLong()),
            progress = elapsed.toFloat() / length,
            next = next,
        )
    }

    /**
     * Teilt den Tag 00:00 bis 24:00 lückenlos in Segmente auf. Der Teil vor dem
     * ersten Block gehört zum letzten Block (er läuft über Mitternacht).
     *
     * @param plan Blöcke des Tagesplans
     * @return Segmente des Tages
     */
    fun daySegments(plan: List<PlanBlock>): List<DaySegment> {
        require(plan.isNotEmpty()) { "Der Plan braucht mindestens einen Block." }
        val blocks = plan.sortedBy { it.start }
        val starts = blocks.map { it.start.toSecondOfDay() }
        val head = if (starts.first() > 0) listOf(DaySegment(blocks.last(), 0, starts.first())) else emptyList()
        return head + blocks.mapIndexed { i, block ->
            DaySegment(block, starts[i], starts.getOrElse(i + 1) { SECONDS_PER_DAY })
        }
    }

    /**
     * Restzeit in Minuten, aufgerundet (wie [formatRemaining]).
     *
     * @param remaining verbleibende Zeit
     * @return Minuten
     */
    fun remainingMinutes(remaining: Duration): Long = ((remaining.seconds + 59) / 60).coerceAtLeast(0)

    /**
     * Restzeit als Text, auf volle Minuten aufgerundet:
     * unter einer Stunde "X Min", sonst "X Std Y Min".
     *
     * @param remaining verbleibende Zeit
     * @return Text wie „4 Std 18 Min“
     */
    fun formatRemaining(remaining: Duration): String {
        val minutes = remainingMinutes(remaining)
        return if (minutes < 60) {
            "$minutes Min"
        } else {
            "${minutes / 60} Std ${minutes % 60} Min"
        }
    }

    /**
     * Millisekunden bis zum nächsten Minutenwechsel (1 bis 60 000).
     *
     * @param now aktueller Zeitpunkt
     * @return Millisekunden
     */
    fun millisToNextMinute(now: LocalTime): Long = 60_000L - (now.second * 1_000L + now.nano / 1_000_000L)

    /**
     * Uhrzeit als "HH:mm".
     *
     * @param time Uhrzeit
     * @return formatierte Uhrzeit
     */
    fun formatClock(time: LocalTime): String = time.format(CLOCK_FORMAT)
}

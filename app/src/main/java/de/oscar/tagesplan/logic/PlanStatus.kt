package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.PlanBlock
import java.time.Duration
import java.time.LocalTime
import java.time.format.DateTimeFormatter

private const val SECONDS_PER_DAY = 24 * 60 * 60

private val CLOCK_FORMAT: DateTimeFormatter = DateTimeFormatter.ofPattern("HH:mm")

/**
 * Zustand des Plans zu einem Zeitpunkt.
 *
 * @property remaining Zeit bis zum Ende des aktuellen Blocks (immer > 0).
 * @property progress bereits vergangener Anteil des aktuellen Blocks, von 0 bis 1.
 * @property next nächster Block; seine Startzeit ist [PlanBlock.start].
 */
data class PlanStatus(
    val current: PlanBlock,
    val remaining: Duration,
    val progress: Float,
    val next: PlanBlock,
)

/**
 * Bestimmt den aktuellen und den nächsten Block für die Uhrzeit [now].
 * Jeder Block läuft bis zum Start des nächsten; der letzte Block des Tages
 * läuft über Mitternacht bis zum ersten Block. Sekundengenau, Nanosekunden
 * werden ignoriert.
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
 * Restzeit als Text, auf volle Minuten aufgerundet:
 * unter einer Stunde "X Min", sonst "X Std Y Min".
 */
fun formatRemaining(remaining: Duration): String {
    val minutes = ((remaining.seconds + 59) / 60).coerceAtLeast(0)
    return if (minutes < 60) {
        "$minutes Min"
    } else {
        "${minutes / 60} Std ${minutes % 60} Min"
    }
}

/** Uhrzeit als "HH:mm". */
fun formatClock(time: LocalTime): String = time.format(CLOCK_FORMAT)

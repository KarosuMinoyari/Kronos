/*
 * Regeln des Baukastens: Blöcke einfügen, verschieben, ändern.
 *
 * Bearbeiten im Baukasten. Der Plan speichert nur Startzeiten; jeder Block läuft bis zum nächsten.
 * Dadurch ist er immer lückenlos und überlappungsfrei. Alle Funktionen arbeiten in Minuten seit Mitternacht
 * (rund um Mitternacht), erwarten Indizes im nach Startzeit sortierten Plan und liefern einen sortierten Plan.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import java.time.LocalTime
import kotlin.math.roundToInt

/** Ergebnis einer Änderung im Baukasten. */
sealed interface EditResult {
    /**
     * Änderung angenommen.
     *
     * @property plan Blöcke des Tagesplans
     */
    data class Ok(val plan: List<PlanBlock>) : EditResult
    /**
     * Änderung abgelehnt.
     *
     * @property reason Begründung
     */
    data class Rejected(val reason: String) : EditResult
}

/** So viele Schritte lassen sich im Baukasten zurücknehmen. */
const val UNDO_LIMIT = 50

/**
 * Rückgängig-Liste des Baukastens; gilt nur, solange er offen ist.
 *
 * @property past frühere Pläne, neuester zuletzt, höchstens [UNDO_LIMIT]
 */
data class PlanHistory(val past: List<List<PlanBlock>> = emptyList()) {
    /** true, wenn ein Schritt zurückgenommen werden kann. */
    val canUndo get() = past.isNotEmpty()

    /**
     * Merkt sich den alten Stand, wenn sich wirklich etwas ändert.
     *
     * @param before Plan vor der Änderung
     * @param after Plan nach der Änderung
     * @return neue Liste, sonst diese
     */
    fun record(before: List<PlanBlock>, after: List<PlanBlock>): PlanHistory =
        if (before.sortedBy { it.start } == after.sortedBy { it.start }) this
        else PlanHistory((past + listOf(before)).takeLast(UNDO_LIMIT))

    /**
     * Ein Schritt zurück.
     *
     * @return voriger Plan und verkürzte Liste, oder null
     */
    fun undo(): Pair<List<PlanBlock>, PlanHistory>? = past.lastOrNull()?.let { it to PlanHistory(past.dropLast(1)) }
}

/** Regeln des Baukastens: Blöcke einfügen, verschieben, ändern. */
object PlanEditing {
    /** Minuten eines Tages; alle Rechnungen laufen rund um Mitternacht */
    const val DAY_MINUTES = 24 * 60

    /** Raster, in das beim Ziehen eingerastet wird */
    const val SNAP_MINUTES = 5

    /** Kein Block wird beim Ziehen kürzer als das. */
    const val MIN_BLOCK_MINUTES = 5

    /**
     * Uhrzeit als Minute des Tages.
     *
     * @param t Uhrzeit
     * @return Minuten seit Mitternacht
     */
    fun minuteOf(t: LocalTime) = t.hour * 60 + t.minute

    /**
     * Minute des Tages als Uhrzeit.
     *
     * @param minute Minute seit Mitternacht
     * @return Uhrzeit
     */
    fun timeOf(minute: Int): LocalTime = LocalTime.of(0, 0).plusMinutes(Math.floorMod(minute, DAY_MINUTES).toLong())

    /**
     * Auf 5 Minuten gerundet und in den Tag gefaltet.
     *
     * @param minute Minute seit Mitternacht
     * @return Minute 0 bis 1439
     */
    fun snapMinute(minute: Float): Int = Math.floorMod((minute / SNAP_MINUTES).roundToInt() * SNAP_MINUTES, DAY_MINUTES)

    /**
     * Grenze vor Block [index] (= sein Start, = Ende des vorigen) nach [toMinute] ziehen.
     * Wird so begrenzt, dass beide Nachbarn mindestens [MIN_BLOCK_MINUTES] behalten. Immer gültig.
     *
     * @param plan Blöcke des Tagesplans
     * @param index laufende Nummer (ab 0)
     * @param toMinute Zielzeit in Minuten seit Mitternacht
     * @return geänderter Plan
     */
    fun resizeBoundary(plan: List<PlanBlock>, index: Int, toMinute: Int): List<PlanBlock> {
        val blocks = plan.sortedBy { it.start }
        val n = blocks.size
        if (n < 2) return blocks
        val s = blocks.starts()
        val prevLen = span(s[(index - 1 + n) % n], s[index])
        val ownLen = span(s[index], s[(index + 1) % n])
        val delta = signedDelta(s[index], toMinute).coerceIn(MIN_BLOCK_MINUTES - prevLen, ownLen - MIN_BLOCK_MINUTES)
        return blocks.moveStart(index, delta).sortedBy { it.start }
    }

    /**
     * Neuen Block [template] um [atMinute] mit [minutes] Länge einsetzen.
     * Er teilt den Block, in den er fällt: danach geht dieser weiter. Reicht der Platz bis zum nächsten Block nicht,
     * endet der neue Block dort (nichts wird überschrieben). Abgelehnt, wenn um [atMinute] schon ein Block beginnt.
     *
     * @param plan Blöcke des Tagesplans
     * @param template Vorlage
     * @param atMinute Zielzeit in Minuten seit Mitternacht
     * @param minutes Länge in Minuten
     * @return neuer Plan oder Ablehnung
     */
    fun placeBlock(plan: List<PlanBlock>, template: PlanBlock, atMinute: Int, minutes: Int): EditResult {
        val blocks = plan.sortedBy { it.start }
        val at = Math.floorMod(atMinute, DAY_MINUTES)
        val s = blocks.starts()
        if (at in s) return EditResult.Rejected("Um ${formatClock(timeOf(at))} beginnt schon ein Block. Etwas daneben ablegen.")
        val new = template.copy(start = timeOf(at))
        if (blocks.isEmpty()) return EditResult.Ok(listOf(new))
        val active = s.indexOfLast { it <= at }.let { if (it == -1) blocks.lastIndex else it }
        val room = span(at, s[(active + 1) % blocks.size])
        val len = minutes.coerceAtLeast(MIN_BLOCK_MINUTES)
        val rest = if (len < room) listOf(blocks[active].copy(start = timeOf(at + len))) else emptyList()
        return EditResult.Ok((blocks + new + rest).sortedBy { it.start })
    }

    /**
     * Block [index] löschen; der vorige Block füllt seine Zeit. Der letzte Block bleibt.
     *
     * @param plan Blöcke des Tagesplans
     * @param index laufende Nummer (ab 0)
     * @return neuer Plan oder Ablehnung
     */
    fun removeBlock(plan: List<PlanBlock>, index: Int): EditResult {
        val blocks = plan.sortedBy { it.start }
        if (blocks.size <= 1) return EditResult.Rejected("Der letzte Block bleibt. Der Plan braucht mindestens einen.")
        return EditResult.Ok(blocks.filterIndexed { j, _ -> j != index })
    }

    /**
     * Block [index] so verschieben, dass er um [toMinute] beginnt.
     * Bleibt er zwischen seinen Nachbarn (beide behalten mindestens [MIN_BLOCK_MINUTES]), wandern Anfang und Ende mit
     * und die Nachbarn werden länger oder kürzer. Sonst springt er: Er wird herausgenommen (der vorige Block füllt die
     * Lücke) und mit seiner Länge an der neuen Stelle eingesetzt wie mit [placeBlock].
     *
     * @param plan Blöcke des Tagesplans
     * @param index laufende Nummer (ab 0)
     * @param toMinute Zielzeit in Minuten seit Mitternacht
     * @return neuer Plan oder Ablehnung
     */
    fun moveBlock(plan: List<PlanBlock>, index: Int, toMinute: Int): EditResult {
        val blocks = plan.sortedBy { it.start }
        val n = blocks.size
        val s = blocks.starts()
        val delta = signedDelta(s[index], toMinute)
        if (delta == 0) return EditResult.Ok(blocks)
        if (n == 1) return EditResult.Ok(blocks.moveStart(0, delta))
        val next = (index + 1) % n
        val fitsBetweenNeighbours = n == 2 || (
            span(s[(index - 1 + n) % n], s[index]) + delta >= MIN_BLOCK_MINUTES &&
                span(s[next], s[(index + 2) % n]) - delta >= MIN_BLOCK_MINUTES
            )
        if (fitsBetweenNeighbours) return EditResult.Ok(blocks.moveStart(index, delta).moveStart(next, delta).sortedBy { it.start })
        val length = span(s[index], s[next])
        return placeBlock(blocks.filterIndexed { j, _ -> j != index }, blocks[index], toMinute, length)
    }

    /**
     * Abstand von [from] bis [to] vorwärts um den Tag, 1..1440 (gleich = ganzer Tag).
     *
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     * @return Minuten
     */
    private fun span(from: Int, to: Int) = Math.floorMod(to - from, DAY_MINUTES).let { if (it == 0) DAY_MINUTES else it }

    /**
     * Kürzeste Verschiebung von [from] nach [to], -720..719.
     *
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     * @return Minuten mit Vorzeichen
     */
    private fun signedDelta(from: Int, to: Int) = Math.floorMod(to - from + DAY_MINUTES / 2, DAY_MINUTES) - DAY_MINUTES / 2

    /**
     * Derselbe Block nach einer Änderung (für die Auswahl im Baukasten): unverändert gefunden, sonst der mit gleichem
     * Namen und gleicher Farbe, dessen Start am nächsten liegt.
     *
     * @param plan geänderter Plan
     * @param old bisher ausgewählter Block
     * @return Block oder null, wenn es keinen mehr gibt
     */
    fun followBlock(plan: List<PlanBlock>, old: PlanBlock): PlanBlock? =
        plan.firstOrNull { it == old }
            ?: plan.filter { it.title == old.title && it.color == old.color }
                .minByOrNull { kotlin.math.abs(signedDelta(minuteOf(old.start), minuteOf(it.start))) }

    /**
     * Startzeiten aller Blöcke.
     *
     * @return Minuten seit Mitternacht
     */
    private fun List<PlanBlock>.starts() = map { minuteOf(it.start) }

    /**
     * Verschiebt den Beginn eines Blocks.
     *
     * @param i laufende Nummer
     * @param delta Verschiebung in Minuten
     * @return geänderte Liste
     */
    private fun List<PlanBlock>.moveStart(i: Int, delta: Int) =
        mapIndexed { j, b -> if (j == i) b.copy(start = timeOf(minuteOf(b.start) + delta)) else b }
}

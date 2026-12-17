/* Unit-Tests zu PlanHistory. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanEditing.followBlock
import de.oscar.tagesplan.global.logik.PlanEditing.moveBlock
import de.oscar.tagesplan.global.logik.PlanEditing.removeBlock
import de.oscar.tagesplan.global.logik.PlanEditing.resizeBoundary
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertSame
import org.junit.Assert.assertTrue
import org.junit.Test

/** Baukasten: Rückgängig und Auswahl, die dem Block nach einer Änderung folgt. */
/** Unit-Tests zu PlanHistory; die Testnamen beschreiben den jeweiligen Fall. */
class PlanHistoryTest {
    private val plan = DefaultPlan.sortedBy { it.start }
    private fun nap(p: List<PlanBlock>) = p.first { it.title == "Nap" }

    @Test
    fun rueckgaengig_schrittFuerSchritt() {
        val a = (moveBlock(plan, plan.indexOf(nap(plan)), 19 * 60) as EditResult.Ok).plan
        val b = resizeBoundary(a, 1, 6 * 60 + 5)
        val h = PlanHistory().record(plan, a).record(a, b)
        assertTrue(h.canUndo)
        val (first, h1) = h.undo()!!
        assertEquals(a, first)
        val (second, h2) = h1.undo()!!
        assertEquals(plan, second)
        assertFalse(h2.canUndo)
        assertNull(h2.undo())
    }

    @Test
    fun rueckgaengig_ohneAenderungKeinSchritt_undHoechstensLimit() {
        val h = PlanHistory()
        assertSame(h, h.record(plan, plan.reversed()))
        var many = PlanHistory()
        repeat(UNDO_LIMIT + 10) { i -> many = many.record(plan, resizeBoundary(plan, 1, 6 * 60 + 5 + i % 2 * 5)) }
        assertEquals(UNDO_LIMIT, many.past.size)
    }

    @Test
    fun auswahl_folgtDemBlock() {
        val old = nap(plan)
        // Länge geändert: Start wandert, Name und Farbe bleiben.
        val p = resizeBoundary(plan, plan.indexOf(old), 13 * 60 + 40)
        assertEquals(LocalTime.of(13, 40), followBlock(p, old)!!.start)
        // Unverändert: genau derselbe.
        assertSame(plan[0], followBlock(plan, plan[0]))
        // Gelöscht: keiner mehr.
        val q = (removeBlock(plan, plan.indexOf(old)) as EditResult.Ok).plan
        assertNull(followBlock(q, old))
    }
}

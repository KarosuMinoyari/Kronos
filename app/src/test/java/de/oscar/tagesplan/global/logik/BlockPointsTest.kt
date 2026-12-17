/* Unit-Tests zu BlockPoints. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanCodec.decodePlan
import de.oscar.tagesplan.global.logik.PlanCodec.encodePlan
import de.oscar.tagesplan.global.logik.QuestRules.blockQuest
import de.oscar.tagesplan.global.logik.QuestRules.blocksToConfirm
import java.time.LocalDate
import java.time.LocalTime
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu BlockPoints; die Testnamen beschreiben den jeweiligen Fall. */
class BlockPointsTest {
    private val today = LocalDate.of(2026, 12, 13)
    private val lernen = DefaultPlan.first { it.title == "Lernen" }

    @Test
    fun standardplan_punkte() {
        assertEquals(mapOf("Aufstehen und Frühstück" to 20, "Lernen" to 20, "Schlafen" to 30), DefaultPlan.filter { it.points > 0 }.associate { it.title to it.points })
        assertEquals(listOf(LocalTime.of(13, 50)), DefaultPlan.filter { it.title == "Lernen" }.map { it.start }) // nur noch ein Lernblock
        assertEquals(0, DefaultPlan.first { it.title == "Vorbereitung" }.points)
    }

    @Test
    fun erledigt_gibtPunkte_einmalProTag_ruecknahme() {
        val q = blockQuest(lernen)
        val s1 = QuestState(points = 5).toggle(q, today)
        assertEquals(25, s1.points)
        assertTrue(q.id in s1.doneOn(today))
        val s2 = s1.toggle(q, today) // nochmal tippen nimmt zurück
        assertEquals(5, s2.points)
    }

    @Test
    fun neuerTag_blockWiederOffen_punkteBleiben() {
        val q = blockQuest(lernen)
        val s1 = QuestState().toggle(q, today)
        val tomorrow = today.plusDays(1)
        assertTrue(s1.doneOn(tomorrow).isEmpty())
        assertEquals(40, s1.toggle(q, tomorrow).points)
    }

    @Test
    fun zweiLernbloeckeGetrennt() {
        val (a, b) = listOf(lernen, lernen.copy(start = LocalTime.of(19, 0))).map(::blockQuest)
        assertTrue(a.id != b.id)
        assertEquals(40, QuestState().toggle(a, today).toggle(b, today).points)
    }

    @Test
    fun knoepfe_nurFuerBegonneneBloeckeMitPunkten() {
        assertEquals(emptyList<PlanBlock>(), blocksToConfirm(DefaultPlan, LocalTime.of(13, 49)))
        assertEquals(listOf(LocalTime.of(13, 50)), blocksToConfirm(DefaultPlan, LocalTime.of(13, 50)).map { it.start })
        assertEquals(1, blocksToConfirm(DefaultPlan, LocalTime.of(23, 0)).size) // Aufstehen und Schlafen zählt der Wecker
    }

    @Test
    fun speicherformat_punkteRundreise_undAlteZeilenBekommenStandard() {
        val plan = listOf(PlanBlock("Sport", LocalTime.of(7, 0), points = 15), PlanBlock("Lernen", LocalTime.of(8, 0), points = 0))
        assertEquals(plan, decodePlan(encodePlan(plan)))
        // Vor 1.10.0 gespeichert: vier Felder, ohne Punkte.
        val old = "06:15\tFF2BD99F\tLernen\t\n09:00\tFF3D9BFF\tUni\tbis 13:00"
        val decoded = decodePlan(old)!!
        assertEquals(20, decoded.first { it.title == "Lernen" }.points)
        assertEquals(0, decoded.first { it.title == "Uni" }.points)
    }
}

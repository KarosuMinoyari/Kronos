/* Unit-Tests zu QuestState. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.Quest
import java.time.LocalDate
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit-Tests zu QuestState; die Testnamen beschreiben den jeweiligen Fall. */
class QuestStateTest {
    private val gym = Quest("gym", "Gym", 30)
    private val push = Quest("pushups", "Liegestütze", 10)
    private val today = LocalDate.of(2026, 12, 13)

    @Test
    fun abhakenGibtPunkte_zurueckNimmtSie() {
        val s1 = QuestState().toggle(gym, today).toggle(push, today)
        assertEquals(40, s1.points)
        assertEquals(setOf("gym", "pushups"), s1.doneOn(today))
        val s2 = s1.toggle(gym, today)
        assertEquals(10, s2.points)
        assertEquals(setOf("pushups"), s2.doneOn(today))
    }

    @Test
    fun neuerTag_questsWiederOffen_punkteBleiben() {
        val s1 = QuestState().toggle(gym, today)
        val tomorrow = today.plusDays(1)
        assertEquals(emptySet<String>(), s1.doneOn(tomorrow))
        val s2 = s1.toggle(gym, tomorrow)
        assertEquals(60, s2.points)
        assertEquals(setOf("gym"), s2.doneOn(tomorrow))
    }
}

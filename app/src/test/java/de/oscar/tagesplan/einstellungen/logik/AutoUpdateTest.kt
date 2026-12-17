/* Unit-Tests zu AutoUpdate. */
package de.oscar.tagesplan.einstellungen.logik

import de.oscar.tagesplan.einstellungen.logik.Versions.isNewer
import org.junit.Assert.assertEquals
import org.junit.Test

/** Unit-Tests zu AutoUpdate; die Testnamen beschreiben den jeweiligen Fall. */
class AutoUpdateTest {
    @Test fun offWithoutQuery() {
        val gate = AutoCheckGate()
        assertEquals(AutoStep.Skip, gate.next(enabled = false, hasToken = true))
        assertEquals(AutoStep.Skip, gate.next(enabled = false, hasToken = true))
    }

    @Test fun atMostOneQueryPerStart() {
        val gate = AutoCheckGate()
        assertEquals(AutoStep.Check, gate.next(enabled = true, hasToken = true))
        assertEquals(AutoStep.Skip, gate.next(enabled = true, hasToken = true))
    }

    @Test fun missingTokenIsOnlyANoteAndUsesTheStart() {
        val gate = AutoCheckGate()
        assertEquals(AutoStep.NoToken, gate.next(enabled = true, hasToken = false))
        assertEquals(AutoStep.Skip, gate.next(enabled = true, hasToken = true))
    }

    @Test fun onlyNewerVersionIsOffered() {
        assertEquals(true, isNewer("v1.20.1", "1.20.0"))
        assertEquals(false, isNewer("v1.20.0", "1.20.0"))
        assertEquals(false, isNewer("v1.20.0-build.7", "1.20.0"))
    }
}

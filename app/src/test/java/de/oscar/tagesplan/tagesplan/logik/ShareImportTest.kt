/* Unit-Tests zu ShareImport. */
package de.oscar.tagesplan.tagesplan.logik

import de.oscar.tagesplan.global.logik.WeekImport
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import de.oscar.tagesplan.tagesplan.logik.ShareImport.MAX_IMPORT_BYTES
import de.oscar.tagesplan.tagesplan.logik.ShareImport.detectImport
import de.oscar.tagesplan.tagesplan.logik.ShareImport.importSchemeAllowed
import de.oscar.tagesplan.tagesplan.logik.ShareImport.importShared
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu ShareImport; die Testnamen beschreiben den jeweiligen Fall. */
class ShareImportTest {
    private val v1 = """{"version":1,"wochenplan":{"mo":[{"von":"08:00","bis":"09:00","titel":"A","typ":"termin"}]}}"""
    private val v2 = """{"version":2,"wochenplan":{"mo":[{"von":"08:00","bis":"09:00","titel":"A","typ":"uni"}],
        "di":{"vorlage":[{"start":"07:00","titel":"Aufstehen"}]},"mi":[],"do":[],"fr":[],"sa":[],"so":[]}}"""

    /** Wie PlanStore.importWeek: speichert nur bei Erfolg. */
    private class FakeStore {
        var saved: String? = null
        fun import(json: String) = parseWeekPlan(json).also { if (it is WeekImport.Ok) saved = json }
    }

    @Test fun detectsWeekPlanByContent() {
        assertEquals(ImportKind.WeekPlan, detectImport(v1))
        assertEquals(ImportKind.WeekPlan, detectImport(v2))
        assertEquals(ImportKind.WeekPlan, detectImport("﻿  $v2\n")) // BOM und Leerraum
        assertEquals(ImportKind.Unknown, detectImport("""{"rezept":{"name":"X"}}"""))
        assertEquals(ImportKind.Unknown, detectImport("""[1,2,3]"""))
        assertEquals(ImportKind.Unknown, detectImport("Hallo, hier ein Text"))
        assertEquals(ImportKind.Unknown, detectImport(""))
    }

    @Test fun sharedChatAnswerWithCodeFence() {
        val chat = "Hier ist dein Wochenplan:\n```json\n$v2\n```\nUnklar: keine."
        assertEquals(ImportKind.WeekPlan, detectImport(chat))
        val store = FakeStore()
        assertFalse(importShared(chat.toByteArray(), false, store::import).error)
        assertEquals(v2, store.saved) // gespeichert wird nur das JSON, nicht der Begleittext
    }

    @Test fun weekPlanIsTakenOverWithConfirmation() {
        val store = FakeStore()
        val n = importShared(v2.toByteArray(), hadWeek = false, importWeek = store::import)
        assertFalse(n.error)
        assertEquals("Wochenplan übernommen: 2 Tage.", n.text)
        assertEquals(v2, store.saved)
    }

    @Test fun replacingIsAlwaysConfirmed() {
        val n = importShared(v1.toByteArray(), hadWeek = true, importWeek = FakeStore()::import)
        assertFalse(n.error)
        assertTrue(n.text.startsWith("Wochenplan übernommen: 1 Tag"))
        assertTrue(n.text.contains("ersetzt"))
    }

    @Test fun invalidOrUnknownChangesNothing() {
        val store = FakeStore()
        val invalid = importShared("""{"version":2,"wochenplan":{"mo":[{"von":"08:00","bis":"09:00","typ":"kino"}]}}""".toByteArray(), true, store::import)
        assertTrue(invalid.error)
        assertTrue(invalid.text.contains("Erlaubt: uni, pause, mensa, nachhilfe"))
        val unknown = importShared("""{"einkauf":["Milch"]}""".toByteArray(), true, store::import)
        assertTrue(unknown.error)
        assertTrue(unknown.text.contains("Unbekanntes Format"))
        val noJson = importShared("kein json".toByteArray(), true, store::import)
        assertTrue(noJson.error)
        assertTrue(noJson.text.contains("kein gültiges JSON"))
        assertTrue(importShared(null, true, store::import).error)
        assertEquals(null, store.saved)
    }

    @Test fun filesOverOneMegabyteAreRejected() {
        val store = FakeStore()
        val big = ByteArray(MAX_IMPORT_BYTES + 1) { ' '.code.toByte() }
        val n = importShared(big, false, store::import)
        assertTrue(n.error)
        assertTrue(n.text.contains("1 MB"))
        assertEquals(null, store.saved)
        assertEquals(1024 * 1024, MAX_IMPORT_BYTES)
    }

    @Test fun onlyLocalContentNoNetwork() {
        assertTrue(importSchemeAllowed("content"))
        assertFalse(importSchemeAllowed("http"))
        assertFalse(importSchemeAllowed("https"))
        assertFalse(importSchemeAllowed("file"))
        assertFalse(importSchemeAllowed(null))
    }
}

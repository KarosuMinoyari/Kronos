package de.oscar.tagesplan.logic

import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class AlarmToneTest {
    private val default = "content://settings/system/alarm_alert"
    private val bell = "content://media/internal/audio/media/42"
    private val file = "content://com.android.providers.media.documents/document/audio%3A7"

    @Test
    fun speichern_gewaehlterTon() {
        assertEquals(bell, storedTone(bell, default))
        assertEquals(file, storedTone(" $file ", default))
    }

    @Test
    fun speichern_standardUndNichtsWirdNull() {
        assertNull(storedTone(default, default))
        assertNull(storedTone(null, default))
        assertNull(storedTone("  ", default))
    }

    @Test
    fun auswahl_vorhandenerTonGilt() {
        assertEquals(bell, effectiveTone(bell) { true })
        assertNull(effectiveTone(null) { true })
    }

    @Test
    fun rueckfall_fehlenderTonWirdStandard() {
        assertNull(effectiveTone(file) { false })
        assertNull(effectiveTone(file) { it != file })
    }

    @Test
    fun reihenfolge_gewaehltZuerstDannStandard_ohneDoppelte() {
        assertEquals(listOf(bell, default), toneCandidates(bell, listOf(default, null, default)))
        assertEquals(listOf(default), toneCandidates(null, listOf(null, default)))
        assertEquals(emptyList<String>(), toneCandidates(null, listOf(null)))
    }
}

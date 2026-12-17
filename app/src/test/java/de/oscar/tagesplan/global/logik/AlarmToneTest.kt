/* Unit-Tests zu AlarmTone. */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.AlarmTones.ALARM_RAMP_MS
import de.oscar.tagesplan.global.logik.AlarmTones.alarmVolume
import de.oscar.tagesplan.global.logik.AlarmTones.effectiveTone
import de.oscar.tagesplan.global.logik.AlarmTones.rampVolume
import de.oscar.tagesplan.global.logik.AlarmTones.storedTone
import de.oscar.tagesplan.global.logik.AlarmTones.toneCandidates
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

/** Unit-Tests zu AlarmTone; die Testnamen beschreiben den jeweiligen Fall. */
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
    fun lautstaerke_standardUndGrenzen() {
        assertEquals(80, alarmVolume(null))
        assertEquals(10, alarmVolume(0)) // nie stumm
        assertEquals(10, alarmVolume(-5))
        assertEquals(100, alarmVolume(150))
        assertEquals(55, alarmVolume(55))
    }

    @Test
    fun lautstaerke_rampeEndetBeimEingestelltenAnteil() {
        assertEquals(0.05f * 0.8f, rampVolume(0, 80), 1e-4f)
        assertEquals(0.8f, rampVolume(ALARM_RAMP_MS, 80), 1e-4f)
        assertEquals(0.8f, rampVolume(10 * ALARM_RAMP_MS, 80), 1e-4f)
        assertEquals(1f, rampVolume(ALARM_RAMP_MS, 100), 1e-4f)
        assertEquals(0.1f, rampVolume(ALARM_RAMP_MS, 0), 1e-4f) // Grenze greift auch hier
    }

    @Test
    fun reihenfolge_gewaehltZuerstDannStandard_ohneDoppelte() {
        assertEquals(listOf(bell, default), toneCandidates(bell, listOf(default, null, default)))
        assertEquals(listOf(default), toneCandidates(null, listOf(null, default)))
        assertEquals(emptyList<String>(), toneCandidates(null, listOf(null)))
    }
}

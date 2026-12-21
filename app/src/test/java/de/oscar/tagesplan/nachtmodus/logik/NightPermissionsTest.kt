package de.oscar.tagesplan.nachtmodus.logik

import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

/** Tests der fehlenden Erlaubnisse der Nachtuhr. */
class NightPermissionsTest {
    @Test
    fun `Nachtuhr aus - nichts fehlt`() {
        assertEquals(emptyList<NightPermission>(), NightPermissions.missing(false, false, true, false))
    }

    @Test
    fun `alles erteilt - nichts fehlt`() {
        assertEquals(emptyList<NightPermission>(), NightPermissions.missing(true, true, true, true))
    }

    @Test
    fun `Overlay fehlt`() {
        assertEquals(listOf(NightPermission.Overlay), NightPermissions.missing(true, false, false, null))
    }

    @Test
    fun `Xiaomi Pop-up fehlt nach Overlay`() {
        assertEquals(
            listOf(NightPermission.Overlay, NightPermission.BackgroundPopup),
            NightPermissions.missing(true, false, true, false),
        )
        assertEquals(listOf(NightPermission.BackgroundPopup), NightPermissions.missing(true, true, true, false))
    }

    @Test
    fun `Pop-up nicht feststellbar oder kein Xiaomi - keine Warnung`() {
        assertEquals(emptyList<NightPermission>(), NightPermissions.missing(true, true, true, null))
        assertEquals(emptyList<NightPermission>(), NightPermissions.missing(true, true, false, false))
    }

    @Test
    fun `Xiaomi wird am Hersteller erkannt`() {
        assertTrue(NightPermissions.isXiaomi("Xiaomi"))
        assertTrue(NightPermissions.isXiaomi(" POCO "))
        assertTrue(NightPermissions.isXiaomi("Redmi"))
        assertFalse(NightPermissions.isXiaomi("samsung"))
    }
}

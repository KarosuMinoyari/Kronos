/* Unit-Tests zu Version. */
package de.oscar.tagesplan.einstellungen.logik

import de.oscar.tagesplan.einstellungen.logik.Versions.apkAssetName
import de.oscar.tagesplan.einstellungen.logik.Versions.isNewer
import de.oscar.tagesplan.einstellungen.logik.Versions.parseVersion
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

/** Unit-Tests zu Version; die Testnamen beschreiben den jeweiligen Fall. */
class VersionTest {
    @Test
    fun lesen_mitPrefixUndBuildAnhang() {
        assertEquals(listOf(1, 9, 0), parseVersion("1.9.0"))
        assertEquals(listOf(1, 9, 0), parseVersion("v1.9.0"))
        assertEquals(listOf(1, 9, 0), parseVersion("v1.9.0-build.12"))
        assertEquals(listOf(10, 0, 3), parseVersion(" 10.0.3 "))
    }

    @Test
    fun lesen_unsinnIstNull() {
        listOf("", "1.9", "1.9.0.1", "a.b.c", "1.-2.0", "build-14").forEach { assertNull(it, parseVersion(it)) }
    }

    @Test
    fun vergleich_numerischNichtAlsText() {
        assertTrue(isNewer("1.10.0", "1.9.0")) // als Text wäre "1.10" < "1.9"
        assertTrue(isNewer("2.0.0", "1.99.99"))
        assertTrue(isNewer("v1.9.1", "1.9.0"))
        assertFalse(isNewer("1.9.0", "1.10.0"))
        assertFalse(isNewer("1.9.0", "1.9.0"))
    }

    @Test
    fun vergleich_buildDerselbenVersionIstNichtNeuer() {
        assertFalse(isNewer("v1.9.0-build.31", "1.9.0"))
    }

    @Test
    fun vergleich_unlesbar() {
        assertFalse(isNewer("build-14", "1.9.0"))
        assertTrue(isNewer("1.9.0", "kaputt"))
    }

    @Test
    fun apkName_wieImWorkflow() {
        assertEquals("kronos-1.9.0.apk", apkAssetName("v1.9.0"))
        assertEquals("kronos-1.9.0-build.31.apk", apkAssetName("v1.9.0-build.31"))
    }
}

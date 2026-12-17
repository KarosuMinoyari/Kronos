/*
 * Versionsnummern lesen und vergleichen.
 */
package de.oscar.tagesplan.einstellungen.logik

/** Versionsnummern lesen und vergleichen. */
object Versions {
    /**
     * "1.9.0", "v1.9.0" oder "1.9.0-build.12" → [1, 9, 0]; null, wenn es keine MAJOR.MINOR.PATCH-Version ist.
     *
     * @param text Text
     * @return [UpdateError]
     */
    fun parseVersion(text: String): List<Int>? {
        val core = text.trim().removePrefix("v").removePrefix("V").substringBefore('-').substringBefore('+')
        val parts = core.split('.')
        if (parts.size != 3) return null
        return parts.map { p -> p.toIntOrNull()?.takeIf { it >= 0 } ?: return null }
    }

    /**
     * Ist [remote] numerisch neuer als [installed]? Unlesbares Remote nie; unlesbares Installiertes gilt als veraltet.
     *
     * @param remote Version des Releases
     * @param installed installierte Version
     * @return true, wenn neuer
     */
    fun isNewer(remote: String, installed: String): Boolean {
        val r = parseVersion(remote) ?: return false
        val i = parseVersion(installed) ?: return true
        return r.zip(i).firstOrNull { (a, b) -> a != b }?.let { (a, b) -> a > b } ?: false
    }

    /**
     * Name der APK im Release zum Tag, wie der Workflow sie hochlädt: v1.9.0 → kronos-1.9.0.apk.
     *
     * @param tag Release-Tag
     * @return Dateiname
     */
    fun apkAssetName(tag: String): String = "kronos-${tag.trim().removePrefix("v")}.apk"
}

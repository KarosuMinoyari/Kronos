/*
 * Prüft, welche Erlaubnisse die Nachtuhr zum selbständigen Aufgehen noch braucht.
 */
package de.oscar.tagesplan.nachtmodus.logik

/** Eine Erlaubnis, ohne die sich die Nachtuhr abends nicht von selbst öffnet. */
enum class NightPermission(
    /** Name, wie ihn die Einstellungen des Handys zeigen */
    val title: String,
) {
    /** „Über anderen Apps anzeigen“ (Android) */
    Overlay("Über anderen Apps anzeigen"),

    /** „Pop-up-Fenster im Hintergrund öffnen“ (nur Xiaomi/HyperOS) */
    BackgroundPopup("Pop-up-Fenster im Hintergrund öffnen"),
}

/** Regeln zu den fehlenden Erlaubnissen der Nachtuhr. */
object NightPermissions {
    /** Hersteller (klein geschrieben), bei denen es die Xiaomi-Erlaubnis „Pop-up-Fenster im Hintergrund“ gibt. */
    private val XIAOMI_BRANDS = setOf("xiaomi", "redmi", "poco")

    /**
     * Ob das Handy von Xiaomi (MIUI/HyperOS) ist.
     *
     * @param manufacturer Herstellername, z. B. `Build.MANUFACTURER`
     * @return true bei Xiaomi, Redmi oder Poco
     */
    fun isXiaomi(manufacturer: String): Boolean = manufacturer.trim().lowercase() in XIAOMI_BRANDS

    /**
     * Welche Erlaubnisse fehlen, damit die Nachtuhr von selbst aufgeht.
     *
     * @param clockOn Schalter „Nachtuhr“; ist er aus, fehlt nichts
     * @param overlayOk „Über anderen Apps anzeigen“ erteilt
     * @param xiaomi Handy von Xiaomi
     * @param backgroundPopupOk „Pop-up-Fenster im Hintergrund“ erteilt, null = nicht feststellbar (dann kein Alarm)
     * @return fehlende Erlaubnisse in der Reihenfolge, in der man sie erteilt
     */
    fun missing(clockOn: Boolean, overlayOk: Boolean, xiaomi: Boolean, backgroundPopupOk: Boolean?): List<NightPermission> {
        if (!clockOn) return emptyList()
        return buildList {
            if (!overlayOk) add(NightPermission.Overlay)
            if (xiaomi && backgroundPopupOk == false) add(NightPermission.BackgroundPopup)
        }
    }
}

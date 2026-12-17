/*
 * Die wählbaren Sortierungen.
 */
/*
 * Sortierung der Listen. Alle Sortierungen sind stabil: Gleichrangiges bleibt in der eigenen Reihenfolge.
 * Die Auswahl wird gespeichert (ViewStore), die Listen selbst ändern sich dadurch nicht.
 */
package de.oscar.tagesplan.global.logik

enum class TodoSort(val label: String) { Own("Eigene"), Time("Tageszeit"), Open("Offen zuerst") }

enum class QuestSort(val label: String) { Standard("Standard"), Open("Offen zuerst"), Points("Punkte") }

enum class DishSort(val label: String) { Ready("Kochbereit"), Name("Name"), CookTime("Kochzeit") }

/** Die wählbaren Sortierungen. */
object SortOrders {
    /** Gespeicherter Name → Wert; Unbekanntes (alte oder kaputte Einträge) → [default]. */
    inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E = enumValues<E>().firstOrNull { it.name == name } ?: default
}

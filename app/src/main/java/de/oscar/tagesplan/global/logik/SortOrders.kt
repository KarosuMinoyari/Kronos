/*
 * Die wählbaren Sortierungen.
 */
/*
 * Sortierung der Listen. Alle Sortierungen sind stabil: Gleichrangiges bleibt in der eigenen Reihenfolge.
 * Die Auswahl wird gespeichert (ViewStore), die Listen selbst ändern sich dadurch nicht.
 */
package de.oscar.tagesplan.global.logik

/**
 * Sortierungen der To-do-Liste.
 *
 * @property label Beschriftung
 */
enum class TodoSort(val label: String) { Own("Eigene"), Time("Tageszeit"), Open("Offen zuerst") }

/**
 * Sortierungen der Extra-Quests.
 *
 * @property label Beschriftung
 */
enum class QuestSort(val label: String) { Standard("Standard"), Open("Offen zuerst"), Points("Punkte") }

/**
 * Sortierungen der Rezepte.
 *
 * @property label Beschriftung
 */
enum class DishSort(val label: String) { Ready("Kochbereit"), Name("Name"), CookTime("Kochzeit") }

/** Die wählbaren Sortierungen. */
object SortOrders {
    /**
     * Gespeicherter Name → Wert; Unbekanntes (alte oder kaputte Einträge) → [default].
     *
     * @param name Name, null = keiner
     * @param default Standardwert
     * @return passender Enum-Wert
     */
    inline fun <reified E : Enum<E>> enumOr(name: String?, default: E): E = enumValues<E>().firstOrNull { it.name == name } ?: default
}

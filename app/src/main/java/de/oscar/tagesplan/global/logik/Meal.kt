/*
 * Die drei Mahlzeiten (von Küche und Quests gebraucht).
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.BreakfastId

/**
 * [todoId] = bisheriger To-do-Eintrag (gleicher Haken, gleiche Punkte, Frühstück beendet den Wecker).
 *
 * @property todoId ID des zugehörigen To-do-Eintrags
 * @property title Titel
 * @property short Kurzname
 * @property padMinutes Zeitfenster vor und nach dem Essens-Block in Minuten
 */
enum class Meal(val todoId: String, val title: String, val short: String, val padMinutes: Int) {
    Breakfast(BreakfastId, "Frühstück", "Früh", 15),
    Lunch("lunch", "Mittagessen", "Mittag", 30),
    Dinner("dinner", "Abendessen", "Abend", 30),
}

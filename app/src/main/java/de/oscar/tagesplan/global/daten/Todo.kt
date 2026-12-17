/*
 * To-do-Modell und Speicher.
 */
package de.oscar.tagesplan.global.daten

import android.content.Context
import de.oscar.tagesplan.global.logik.TodoRules.decodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.encodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.legacyTodoOrder
import java.time.LocalTime

/** Frühstück abhaken beendet die Wiederholungen des Weckers (Beweis: wirklich aus dem Bett). */
const val BreakfastId = "breakfast"

const val MAX_TODO_POINTS = 10

val DefaultTodos: List<TodoItem> = listOf(
    TodoItem(BreakfastId, "Frühstück", LocalTime.of(5, 45), 5),
    TodoItem("lunch", "Mittagessen", LocalTime.of(13, 0), 5),
    TodoItem("dinner", "Abendessen", LocalTime.of(18, 30), 5),
)

/**
 * Täglich wiederkehrender Eintrag der To-do-Liste. [id] nie ändern (gespeichert, verknüpft Abhaken und Wecker).
 * [time] ordnet den Eintrag einer Uhrzeit zu (nur Anzeige und Sortierung), [points] 0 bis [MAX_TODO_POINTS].
 *
 * @property id eindeutige ID
 * @property name Name
 * @property time Uhrzeit
 * @property points Punkte
 */
data class TodoItem(val id: String, val name: String, val time: LocalTime? = null, val points: Int = 0)

/**
 * Wie ein Eintrag abgehakt wurde. Vorbereitet für später: Foto-Erkennung lokal auf dem Handy
 * (z. B. ML Kit Image Labeling) ruft `completeTodo(…, TodoProof.Photo)` auf. Noch nicht gebaut.
 */
enum class TodoProof { Tap, Photo }

/**
 * Speichert die Einträge der To-do-Liste; ohne Eintrag gilt [DefaultTodos]. Abgehakt wird über [QuestStore].
 *
 * @param context Android-Context
 */
class TodoStore(context: Context) {
    private val prefs = context.getSharedPreferences("todo", Context.MODE_PRIVATE)

    /**
     * Gespeicherte Reihenfolge = Anzeige (seit 1.14.0, per Griff änderbar). Ältere Listen einmalig nach Uhrzeit.
     *
     * @return Einträge in Anzeige-Reihenfolge
     */
    fun load(): List<TodoItem> {
        val items = prefs.getString("items", null)?.let(::decodeTodos) ?: return DefaultTodos
        return if (prefs.getBoolean("ordered", false)) items else legacyTodoOrder(items)
    }

    /**
     * Speichert die Einträge in ihrer Reihenfolge.
     *
     * @param items Einträge der To-do-Liste
     */
    fun save(items: List<TodoItem>) {
        prefs.edit().putString("items", encodeTodos(items)).putBoolean("ordered", true).apply()
    }
}

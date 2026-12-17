package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.Meal
import de.oscar.tagesplan.logic.TaskLevel
import de.oscar.tagesplan.logic.TaskMerge
import de.oscar.tagesplan.logic.TaskPlan
import de.oscar.tagesplan.logic.mergeTasks
import de.oscar.tagesplan.logic.decodeTodos
import de.oscar.tagesplan.logic.encodeTodos
import de.oscar.tagesplan.logic.legacyTodoOrder
import java.time.LocalDate
import java.time.LocalTime

/**
 * Eintrag der To-do-Liste. [id] nie ändern (gespeichert, verknüpft Abhaken und Wecker). [time] ordnet einer Uhrzeit zu
 * (nur Anzeige und Sortierung). Mahlzeiten bringen feste [points] (0 bis [MAX_TODO_POINTS]); eigene Aufgaben XP nach
 * [level] und sind nach [plan] dran (seit 1.46.0, vorher immer täglich mit Punkten). Nur bei täglich und Wochentagen
 * (seit 1.49.0, aus dem Import): gilt von [from] bis [to] (eingeschlossen, null = offen), nicht an den Tagen in [skip].
 */
data class TodoItem(
    val id: String,
    val name: String,
    val time: LocalTime? = null,
    val points: Int = 0,
    val level: TaskLevel = TaskLevel.Easy,
    val plan: TaskPlan = TaskPlan.Daily,
    val from: LocalDate? = null,
    val to: LocalDate? = null,
    val skip: Set<LocalDate> = emptySet(),
) {
    /** Mahlzeit (Frühstück, Mittag, Abend): Teller auf Heute, feste Punkte, kein Budget. */
    val isMeal: Boolean get() = Meal.entries.any { it.todoId == id }
}

/** Frühstück abhaken beendet die Wiederholungen des Weckers (Beweis: wirklich aus dem Bett). */
const val BreakfastId = "breakfast"
const val MAX_TODO_POINTS = 10

val DefaultTodos: List<TodoItem> = listOf(
    TodoItem(BreakfastId, "Frühstück", LocalTime.of(5, 45), 5),
    TodoItem("lunch", "Mittagessen", LocalTime.of(13, 0), 5),
    TodoItem("dinner", "Abendessen", LocalTime.of(18, 30), 5),
)

/**
 * Wie ein Eintrag abgehakt wurde. Vorbereitet für später: Foto-Erkennung lokal auf dem Handy
 * (z. B. ML Kit Image Labeling) ruft `completeTodo(…, TodoProof.Photo)` auf. Noch nicht gebaut.
 */
enum class TodoProof { Tap, Photo }

/** Speichert die Einträge der To-do-Liste; ohne Eintrag gilt [DefaultTodos]. Abgehakt wird über [QuestStore]. */
class TodoStore(context: Context) {
    private val prefs = context.getSharedPreferences("todo", Context.MODE_PRIVATE)

    /** Gespeicherte Reihenfolge = Anzeige (seit 1.14.0, per Griff änderbar). Ältere Listen einmalig nach Uhrzeit. */
    fun load(): List<TodoItem> {
        val items = prefs.getString("items", null)?.let(::decodeTodos) ?: return DefaultTodos
        return if (prefs.getBoolean("ordered", false)) items else legacyTodoOrder(items)
    }

    /** Aufgaben aus einer Datei übernehmen (gleiche ID ersetzt, neue ans Ende) und speichern. */
    fun merge(incoming: List<TodoItem>): TaskMerge {
        val (items, result) = mergeTasks(load(), incoming)
        save(items)
        return result
    }

    fun save(items: List<TodoItem>) {
        prefs.edit().putString("items", encodeTodos(items)).putBoolean("ordered", true).apply()
        // Fortschritt gelöschter Aufgaben aufräumen.
        val ids = items.map { it.id }.toSet()
        progress = progress.filterKeys { it.substringBefore('@') in ids }
    }

    /**
     * Fortschritt längerer Aufgaben: Schlüssel „ID@Beginn des Zeitraums“ → Schritte und Tag des letzten Schritts.
     * Vergangene Zeiträume fallen nach 40 Tagen weg.
     */
    var progress: Map<String, Pair<Int, LocalDate>>
        get() = prefs.getString("progress", null).orEmpty().lines().mapNotNull { line ->
            val f = line.split('\t')
            runCatching { f[0] to (f[1].toInt() to LocalDate.parse(f[2])) }.getOrNull()
        }.toMap()
        set(v) {
            val keep = LocalDate.now().minusDays(40)
            val text = v.filter { (_, p) -> !p.second.isBefore(keep) }.entries.joinToString("\n") { (k, p) -> "$k\t${p.first}\t${p.second}" }
            prefs.edit().putString("progress", text).apply()
        }
}

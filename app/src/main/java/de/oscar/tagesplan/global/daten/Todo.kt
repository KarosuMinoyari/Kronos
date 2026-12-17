/*
 * To-do-Modell und Speicher: Mahlzeiten und eigene Aufgaben (Zeitpläne in Tasks.kt, Speicherformat in TodoState.kt).
 */
package de.oscar.tagesplan.global.daten

import de.oscar.tagesplan.global.logik.TaskImportRules.mergeTasks
import de.oscar.tagesplan.global.logik.TaskMerge
import java.time.LocalDate
import de.oscar.tagesplan.global.logik.TaskPlan
import de.oscar.tagesplan.global.logik.TaskLevel
import de.oscar.tagesplan.global.logik.Meal
import android.content.Context
import de.oscar.tagesplan.global.logik.TodoRules.decodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.encodeTodos
import de.oscar.tagesplan.global.logik.TodoRules.legacyTodoOrder
import java.time.LocalTime

/** Frühstück abhaken beendet die Wiederholungen des Weckers (Beweis: wirklich aus dem Bett). */
const val BreakfastId = "breakfast"

/** Höchstens so viele Punkte je Aufgabe */
const val MAX_TODO_POINTS = 10

/** Startliste: die drei Mahlzeiten passend zum Standard-Tagesplan */
val DefaultTodos: List<TodoItem> = listOf(
    TodoItem(BreakfastId, "Frühstück", LocalTime.of(5, 45), 5),
    TodoItem("lunch", "Mittagessen", LocalTime.of(13, 0), 5),
    TodoItem("dinner", "Abendessen", LocalTime.of(18, 30), 5),
)

/**
 * Eintrag der To-do-Liste. [id] nie ändern (gespeichert, verknüpft Abhaken und Wecker). [time] ordnet den Eintrag einer
 * Uhrzeit zu (nur Anzeige und Sortierung). Mahlzeiten bringen feste [points] (0 bis [MAX_TODO_POINTS]) und sind
 * täglich; eigene Aufgaben bringen XP nach [level] und sind nach [plan] dran. [from], [to] und [skip] gibt es nur bei
 * täglich und Wochentagen und nur aus einer importierten Datei.
 *
 * @property id eindeutige ID
 * @property name Name
 * @property time Uhrzeit
 * @property points Punkte (Mahlzeiten)
 * @property level Stufe (eigene Aufgaben)
 * @property plan Zeitplan (eigene Aufgaben)
 * @property from gilt ab (eingeschlossen), null = offen
 * @property to gilt bis (eingeschlossen), null = offen
 * @property skip Ausnahmetage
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
     * Aufgaben aus einer Datei übernehmen (gleiche ID ersetzt, neue ans Ende) und speichern.
     *
     * @param incoming geprüfte Aufgaben
     * @return Zählung
     */
    fun merge(incoming: List<TodoItem>): TaskMerge {
        val (items, result) = mergeTasks(load(), incoming)
        save(items)
        return result
    }

    /**
     * Speichert die Einträge in ihrer Reihenfolge.
     *
     * @param items Einträge der To-do-Liste
     */
    fun save(items: List<TodoItem>) {
        prefs.edit().putString("items", encodeTodos(items)).putBoolean("ordered", true).apply()
        // Fortschritt gelöschter Aufgaben aufräumen.
        val ids = items.map { it.id }.toSet()
        progress = progress.filterKeys { it.substringBefore('@') in ids }
    }

    /** Fortschritt längerer Aufgaben: „ID@Beginn“ → Schritte und Tag des letzten Schritts; nach 40 Tagen weg. */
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

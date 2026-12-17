/*
 * Regeln und Speicherformat der To-do-Liste (Modell in Todo.kt); Abhaken läuft über [QuestState].
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.TaskRules.encodeTaskPlan
import de.oscar.tagesplan.global.logik.TaskRules.decodeTaskPlan
import de.oscar.tagesplan.global.daten.BreakfastId
import de.oscar.tagesplan.global.daten.MAX_TODO_POINTS
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.daten.TodoProof
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import java.time.LocalDate
import java.time.LocalTime

/** Regeln und Speicherformat der To-do-Liste. */
object TodoRules {
    /**
     * Ein To-do als Quest (einmal pro Tag, Rücknahme, am neuen Tag wieder offen): Mahlzeiten mit festen Punkten ohne
     * Budget, eigene Aufgaben mit den XP ihrer Stufe im Tagesbudget.
     *
     * @param item Eintrag der To-do-Liste
     * @return Quest
     */
    fun todoQuest(item: TodoItem) =
        if (item.isMeal) Quest("todo:${item.id}", item.name, item.points, kind = XpKind.Auto)
        else Quest("todo:${item.id}", item.name, item.level.xp, kind = XpKind.Own, refund = item.points)

    /**
     * Ob das Frühstück an [day] abgehakt ist.
     *
     * @param quests Punktestand und erledigte Quests
     * @param day betroffener Tag
     * @return true, wenn abgehakt
     */
    fun breakfastDone(quests: QuestState, day: LocalDate) = "todo:$BreakfastId" in quests.doneOn(day)

    /**
     * Hakt [item] ab. Antippen schaltet um (nochmal tippen nimmt zurück); ein Foto-Beweis hakt nur ab, nimmt nie zurück.
     *
     * @param quests Punktestand und erledigte Quests
     * @param item Eintrag der To-do-Liste
     * @param day betroffener Tag
     * @param proof Art des Abhakens
     * @return neuer Punktestand
     */
    fun completeTodo(quests: QuestState, item: TodoItem, day: LocalDate, proof: TodoProof = TodoProof.Tap): QuestState {
        val quest = todoQuest(item)
        if (proof == TodoProof.Photo && quest.id in quests.doneOn(day)) return quests
        return quests.toggle(quest, day)
    }

    /**
     * Neue, eindeutige ID für einen eigenen Eintrag.
     *
     * @param items Einträge der To-do-Liste
     * @return freie ID
     */
    fun newTodoId(items: List<TodoItem>): String =
        generateSequence(1) { it + 1 }.map { "todo$it" }.first { id -> items.none { it.id == id } }

    /**
     * Eintrag von Platz [from] nach [to] verschieben (Ziehen am Griff); Ziel wird in die Liste begrenzt, ungültiges [from] ändert nichts.
     *
     * @param items Einträge der To-do-Liste
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     * @return umsortierte Liste
     */
    fun moveTodo(items: List<TodoItem>, from: Int, to: Int): List<TodoItem> {
        if (from !in items.indices) return items
        return items.toMutableList().apply { add(to.coerceIn(indices), removeAt(from)) }
    }

    /**
     * Listen von vor 1.14.0 wurden nach Uhrzeit angezeigt: einmalig so übernehmen, Einträge ohne Uhrzeit ans Ende.
     *
     * @param items Einträge der To-do-Liste
     * @return Liste nach Uhrzeit
     */
    fun legacyTodoOrder(items: List<TodoItem>): List<TodoItem> = items.sortedBy { it.time ?: LocalTime.MAX }

    /**
     * Eine Zeile pro Eintrag: ID, Uhrzeit (leer = keine), Punkte, Name, Stufe, Zeitplan, von, bis,
     * Ausnahmetage mit Komma (leer = keine). Ältere Zeilen haben die hinteren Spalten nicht.
     *
     * @param items Einträge der To-do-Liste
     * @return Speichertext
     */
    fun encodeTodos(items: List<TodoItem>): String = items.joinToString("\n") {
        listOf(
            it.id, it.time?.let(::formatClock).orEmpty(), it.points.toString(), it.name.replace('\t', ' ').replace('\n', ' '),
            it.level.code.toString(), encodeTaskPlan(it.plan),
            it.from?.toString().orEmpty(), it.to?.toString().orEmpty(), it.skip.sorted().joinToString(","),
        ).joinToString("\t")
    }

    /**
     * null bei kaputtem Text (dann gilt die Standardliste).
     *
     * @param text Text
     * @return Einträge oder null
     */
    fun decodeTodos(text: String): List<TodoItem>? = runCatching {
        if (text.isBlank()) return emptyList()
        text.lines().map { line ->
            val f = line.split('\t')
            TodoItem(
                f[0], f[3], f[1].takeIf { it.isNotBlank() }?.let { parseClock(it)!! }, f[2].toInt().coerceIn(0, MAX_TODO_POINTS),
                TaskLevel.entries.firstOrNull { it.code == f.getOrNull(4)?.firstOrNull() } ?: TaskLevel.Easy,
                decodeTaskPlan(f.getOrNull(5)),
                f.getOrNull(6)?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
                f.getOrNull(7)?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
                f.getOrNull(8).orEmpty().split(',').filter { it.isNotBlank() }.map(LocalDate::parse).toSet(),
            )
        }
    }.getOrNull()
}

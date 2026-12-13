package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.BreakfastId
import de.oscar.tagesplan.data.MAX_TODO_POINTS
import de.oscar.tagesplan.data.Quest
import de.oscar.tagesplan.data.TodoItem
import de.oscar.tagesplan.data.TodoProof
import java.time.LocalDate

/** Ein To-do als Quest: gleiche Punkte- und Tageslogik (einmal pro Tag, Rücknahme, am neuen Tag wieder offen). */
fun todoQuest(item: TodoItem) = Quest("todo:${item.id}", item.name, item.points)

fun breakfastDone(quests: QuestState, day: LocalDate) = "todo:$BreakfastId" in quests.doneOn(day)

/**
 * Hakt [item] ab. Antippen schaltet um (nochmal tippen nimmt zurück); ein Foto-Beweis hakt nur ab, nimmt nie zurück.
 */
fun completeTodo(quests: QuestState, item: TodoItem, day: LocalDate, proof: TodoProof = TodoProof.Tap): QuestState {
    val quest = todoQuest(item)
    if (proof == TodoProof.Photo && quest.id in quests.doneOn(day)) return quests
    return quests.toggle(quest, day)
}

/** Neue, eindeutige ID für einen eigenen Eintrag. */
fun newTodoId(items: List<TodoItem>): String =
    generateSequence(1) { it + 1 }.map { "todo$it" }.first { id -> items.none { it.id == id } }

/** Eine Zeile pro Eintrag: ID, Uhrzeit (leer = keine), Punkte, Name. */
fun encodeTodos(items: List<TodoItem>): String = items.joinToString("\n") {
    listOf(it.id, it.time?.let(::formatClock).orEmpty(), it.points.toString(), it.name.replace('\t', ' ').replace('\n', ' ')).joinToString("\t")
}

/** null bei kaputtem Text (dann gilt die Standardliste). */
fun decodeTodos(text: String): List<TodoItem>? = runCatching {
    if (text.isBlank()) return emptyList()
    text.lines().map { line ->
        val f = line.split('\t')
        TodoItem(f[0], f[3], f[1].takeIf { it.isNotBlank() }?.let { parseClock(it)!! }, f[2].toInt().coerceIn(0, MAX_TODO_POINTS))
    }
}.getOrNull()

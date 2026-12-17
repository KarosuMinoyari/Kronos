package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.BreakfastId
import de.oscar.tagesplan.data.MAX_TODO_POINTS
import de.oscar.tagesplan.data.Quest
import de.oscar.tagesplan.data.TodoItem
import de.oscar.tagesplan.data.TodoProof
import java.time.LocalDate
import java.time.LocalTime

/**
 * Ein To-do als Quest (einmal pro Tag, Rücknahme, am neuen Tag wieder offen): Mahlzeiten mit festen Punkten ohne Budget,
 * eigene Aufgaben mit XP ihrer Stufe im Tagesbudget.
 */
fun todoQuest(item: TodoItem) =
    if (item.isMeal) Quest("todo:${item.id}", item.name, item.points, kind = XpKind.Auto)
    else Quest("todo:${item.id}", item.name, item.level.xp, kind = XpKind.Own)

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

/** Eintrag von Platz [from] nach [to] verschieben (Ziehen am Griff); Ziel wird in die Liste begrenzt, ungültiges [from] ändert nichts. */
fun moveTodo(items: List<TodoItem>, from: Int, to: Int): List<TodoItem> {
    if (from !in items.indices) return items
    return items.toMutableList().apply { add(to.coerceIn(indices), removeAt(from)) }
}

/** Listen von vor 1.14.0 wurden nach Uhrzeit angezeigt: einmalig so übernehmen, Einträge ohne Uhrzeit ans Ende. */
fun legacyTodoOrder(items: List<TodoItem>): List<TodoItem> = items.sortedBy { it.time ?: LocalTime.MAX }

/**
 * Eine Zeile pro Eintrag: ID, Uhrzeit (leer = keine), Punkte, Name, Stufe, Plan (seit 1.46.0), von, bis, Ausnahmetage
 * mit Komma (seit 1.49.0, leer = keine). Ältere Zeilen haben die hinteren Spalten nicht.
 */
fun encodeTodos(items: List<TodoItem>): String = items.joinToString("\n") {
    listOf(
        it.id, it.time?.let(::formatClock).orEmpty(), it.points.toString(), it.name.replace('\t', ' ').replace('\n', ' '),
        it.level.code.toString(), encodeTaskPlan(it.plan),
        it.from?.toString().orEmpty(), it.to?.toString().orEmpty(), it.skip.sorted().joinToString(","),
    ).joinToString("\t")
}

/** null bei kaputtem Text (dann gilt die Standardliste). Alte eigene Einträge werden „Leicht“ und täglich. */
fun decodeTodos(text: String): List<TodoItem>? = runCatching {
    if (text.isBlank()) return emptyList()
    text.lines().map { line ->
        val f = line.split('\t')
        TodoItem(
            f[0], f[3], f[1].takeIf { it.isNotBlank() }?.let { parseClock(it)!! }, f[2].toInt().coerceIn(0, MAX_TODO_POINTS),
            TaskLevel.of(f.getOrNull(4)?.firstOrNull()), decodeTaskPlan(f.getOrNull(5)),
            f.getOrNull(6)?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
            f.getOrNull(7)?.takeIf { it.isNotBlank() }?.let(LocalDate::parse),
            f.getOrNull(8).orEmpty().split(',').filter { it.isNotBlank() }.map(LocalDate::parse).toSet(),
        )
    }
}.getOrNull()

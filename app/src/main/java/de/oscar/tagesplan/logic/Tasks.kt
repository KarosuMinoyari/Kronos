package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.Quest
import de.oscar.tagesplan.data.TodoItem
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * Eigene Aufgaben (seit 1.46.0, in der To-do-Liste): Tagesaufgaben (täglich, an Wochentagen, einmal an einem Datum)
 * zählen zum Tagesbudget, längere Aufgaben (eine Kalenderwoche oder n Tage, optional mit Anzahl) zum Wochenbudget.
 */

/** Wann eine eigene Aufgabe dran ist. */
sealed interface TaskPlan {
    data object Daily : TaskPlan
    data class Weekdays(val days: Set<DayOfWeek>) : TaskPlan
    data class Once(val date: LocalDate) : TaskPlan

    /**
     * Längere Aufgabe ab [start]: [week] = Kalenderwoche Mo–So, sonst [days] Tage (1–[MAX_SPAN_DAYS]), nie über das
     * Saisonende. [target] Schritte bis fertig (1 = einmal abhaken), [repeat] = danach beginnt der nächste Zeitraum.
     */
    data class Span(val start: LocalDate, val week: Boolean, val days: Int = 7, val target: Int = 1, val repeat: Boolean = false) : TaskPlan
}

const val MAX_SPAN_DAYS = 28
const val MAX_SPAN_TARGET = 20

/** Ein Zeitraum einer längeren Aufgabe. */
data class Period(val start: LocalDate, val end: LocalDate) {
    fun daysLeft(today: LocalDate) = ChronoUnit.DAYS.between(today, end).toInt() + 1
}

fun TodoItem.isLong() = plan is TaskPlan.Span

/** Tagesaufgabe (oder Mahlzeit) an [date] dran? Längere Aufgaben nie (die haben [periodOn]). */
fun TodoItem.isDueOn(date: LocalDate): Boolean = when (val p = plan) {
    TaskPlan.Daily -> inWindow(date)
    is TaskPlan.Weekdays -> date.dayOfWeek in p.days && inWindow(date)
    is TaskPlan.Once -> p.date == date
    is TaskPlan.Span -> false
}

/** Täglich und Wochentage: innerhalb von „von“ bis „bis“ und kein Ausnahmetag (ohne Angaben immer). */
private fun TodoItem.inWindow(date: LocalDate) =
    (from == null || !date.isBefore(from)) && (to == null || !date.isAfter(to)) && date !in skip

/** Zeitraum einer längeren Aufgabe, der [date] enthält; null = keiner (vorher, vorbei ohne Wiederholung, keine längere Aufgabe). */
fun TodoItem.periodOn(date: LocalDate): Period? {
    val span = plan as? TaskPlan.Span ?: return null
    var start = if (span.week) span.start.with(DayOfWeek.MONDAY) else span.start
    if (date.isBefore(start)) return null
    while (true) {
        val length = if (span.week) 7L else span.days.coerceIn(1, MAX_SPAN_DAYS).toLong()
        val end = minOf(start.plusDays(length - 1), seasonOf(start).end)
        if (!date.isAfter(end)) return Period(start, end)
        if (!span.repeat) return null
        start = end.plusDays(1)
    }
}

/**
 * Abgelaufen: längere Aufgabe ohne Wiederholung, deren Zeitraum vorbei ist, einmalige Aufgabe in der Vergangenheit
 * oder tägliche/Wochentags-Aufgabe nach ihrem „bis“.
 */
fun TodoItem.isOver(today: LocalDate): Boolean = when (val p = plan) {
    is TaskPlan.Once -> p.date.isBefore(today)
    is TaskPlan.Span -> periodOn(today) == null && !today.isBefore(if (p.week) p.start.with(DayOfWeek.MONDAY) else p.start)
    else -> to?.isBefore(today) == true
}

/** Schlüssel des Fortschritts einer längeren Aufgabe in einem Zeitraum (zugleich Teil der Quest-ID). */
fun progressKey(item: TodoItem, period: Period) = "${item.id}@${period.start}"

/** Längere Aufgabe als Quest: gezahlt beim letzten Schritt, zählt zum Wochenbudget. */
fun longQuest(item: TodoItem, period: Period) =
    Quest("long:${progressKey(item, period)}", item.name, item.level.longXp, kind = XpKind.Long)

/** Kurztext, wann die Aufgabe dran ist („Mo, Mi, Fr“, „17.12.“, „Woche · 3×“). */
fun planLabel(plan: TaskPlan): String = when (plan) {
    TaskPlan.Daily -> "täglich"
    is TaskPlan.Weekdays -> DayOfWeek.entries.filter { it in plan.days }.joinToString(", ") { WEEKDAY_SHORT[it.ordinal] }
    is TaskPlan.Once -> "%02d.%02d.".format(plan.date.dayOfMonth, plan.date.monthValue)
    is TaskPlan.Span -> (if (plan.week) "Woche" else "${plan.days} Tage") +
        (if (plan.target > 1) " · ${plan.target}×" else "") + (if (plan.repeat) " · wiederholt" else "")
}

/**
 * Plan samt Zeitraum der Aufgabe („täglich · 19.12.–12.02. · ohne 01.01.“). Längere Aufgaben mit n Tagen nennen ihren
 * Beginn („10 Tage · ab 22.12.“), damit gleichnamige auseinanderzuhalten sind.
 */
fun taskLabel(item: TodoItem): String {
    val start = (item.plan as? TaskPlan.Span)?.takeIf { !it.week }?.let { "ab ${short(it.start)}" }
    return listOfNotNull(planLabel(item.plan), windowLabel(item) ?: start).joinToString(" · ")
}

private fun short(d: LocalDate) = "%02d.%02d.".format(d.dayOfMonth, d.monthValue)

/** Zeitraum und Ausnahmen bei täglich/Wochentagen („19.12.–12.02. · ohne 01.01.“); null = keine. */
fun windowLabel(item: TodoItem): String? {
    if (item.plan !is TaskPlan.Daily && item.plan !is TaskPlan.Weekdays) return null
    val range = when {
        item.from != null && item.to != null -> "${short(item.from)}–${short(item.to)}"
        item.from != null -> "ab ${short(item.from)}"
        item.to != null -> "bis ${short(item.to)}"
        else -> null
    }
    val skip = when (item.skip.size) {
        0 -> null
        in 1..2 -> "ohne " + item.skip.sorted().joinToString(", ") { short(it) }
        else -> "ohne ${item.skip.size} Tage"
    }
    return listOfNotNull(range, skip).joinToString(" · ").ifEmpty { null }
}

val WEEKDAY_SHORT = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

// --- Speicherformat des Plans (Spalte in der To-do-Zeile) ---

/** „d“ täglich, „w1357“ Wochentage (1 = Montag), „o2026-12-17“ einmal, „s2026-12-14,w,7,3,r“ längere Aufgabe. */
fun encodeTaskPlan(plan: TaskPlan): String = when (plan) {
    TaskPlan.Daily -> "d"
    is TaskPlan.Weekdays -> "w" + plan.days.map { it.value }.sorted().joinToString("")
    is TaskPlan.Once -> "o${plan.date}"
    is TaskPlan.Span -> "s${plan.start},${if (plan.week) "w" else "n"},${plan.days},${plan.target},${if (plan.repeat) "r" else "-"}"
}

fun decodeTaskPlan(text: String?): TaskPlan = runCatching {
    val t = text.orEmpty()
    when (t.firstOrNull()) {
        'w' -> TaskPlan.Weekdays(t.drop(1).map { DayOfWeek.of(it.digitToInt()) }.toSet()).takeIf { it.days.isNotEmpty() } ?: TaskPlan.Daily
        'o' -> TaskPlan.Once(LocalDate.parse(t.drop(1)))
        's' -> t.drop(1).split(',').let { f ->
            TaskPlan.Span(LocalDate.parse(f[0]), f[1] == "w", f[2].toInt().coerceIn(1, MAX_SPAN_DAYS), f[3].toInt().coerceIn(1, MAX_SPAN_TARGET), f[4] == "r")
        }
        else -> TaskPlan.Daily
    }
}.getOrDefault(TaskPlan.Daily)

/** Datum aus dem Editor: „17.12.2026“, „17.12.“ (dieses Jahr, schon vorbei = nächstes) oder „2026-12-17“; null = unlesbar. */
fun parseTaskDate(text: String, today: LocalDate): LocalDate? = runCatching {
    val t = text.trim()
    if ('-' in t) return@runCatching LocalDate.parse(t)
    val f = t.trimEnd('.').split('.').map(String::trim)
    when (f.size) {
        3 -> LocalDate.of(f[2].toInt().let { if (it < 100) 2000 + it else it }, f[1].toInt(), f[0].toInt())
        2 -> LocalDate.of(today.year, f[1].toInt(), f[0].toInt()).let { if (it.isBefore(today)) it.plusYears(1) else it }
        else -> null
    }
}.getOrNull()

/** Datum für den Editor („17.12.2026“). */
fun formatTaskDate(date: LocalDate) = "%02d.%02d.%d".format(date.dayOfMonth, date.monthValue, date.year)

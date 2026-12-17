/*
 * Eigene Aufgaben (in der To-do-Liste): Tagesaufgaben (täglich, an Wochentagen, einmal) zählen zum Tagesbudget aus
 * Xp.kt, längere Aufgaben (Kalenderwoche oder n Tage, optional mit Anzahl) zum Wochenbudget. Hier stehen Stufen,
 * Zeitpläne, Zeiträume und das Speicherformat der Plan-Spalte in TodoState.kt.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.XpRules.seasonOf
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/** Längere Aufgaben bringen so viel Mal die XP ihrer Stufe. */
const val LONG_TASK_FACTOR = 3

/**
 * Schwierigkeit eigener Aufgaben und Blöcke (Schwer = 2 × Leicht).
 *
 * @property code Buchstabe im Speicherformat (nie ändern)
 * @property label Anzeigename
 * @property xp XP einer Tagesaufgabe
 */
enum class TaskLevel(val code: Char, val label: String, val xp: Int) {
    Easy('e', "Leicht", 10),
    Medium('m', "Mittel", 15),
    Hard('h', "Schwer", 20);

    /** XP als längere Aufgabe. */
    val longXp: Int get() = xp * LONG_TASK_FACTOR
}

/** Längster Zeitraum einer längeren Aufgabe in Tagen. */
const val MAX_SPAN_DAYS = 28

/** Höchste Anzahl an Schritten einer längeren Aufgabe. */
const val MAX_SPAN_TARGET = 20

/** Wann eine eigene Aufgabe dran ist. */
sealed interface TaskPlan {
    /** Jeden Tag. */
    data object Daily : TaskPlan

    /**
     * An festen Wochentagen.
     *
     * @property days Wochentage
     */
    data class Weekdays(val days: Set<DayOfWeek>) : TaskPlan

    /**
     * Einmal an einem Datum.
     *
     * @property date Datum
     */
    data class Once(val date: LocalDate) : TaskPlan

    /**
     * Längere Aufgabe; ein Zeitraum geht nie über das Saisonende hinaus.
     *
     * @property start Beginn
     * @property week true = Kalenderwoche Mo–So, sonst [days] Tage
     * @property days Länge in Tagen (1 bis [MAX_SPAN_DAYS])
     * @property target Schritte bis fertig (1 = einmal abhaken)
     * @property repeat true = danach beginnt der nächste Zeitraum
     */
    data class Span(val start: LocalDate, val week: Boolean, val days: Int = 7, val target: Int = 1, val repeat: Boolean = false) : TaskPlan
}

/**
 * Ein Zeitraum einer längeren Aufgabe.
 *
 * @property start erster Tag
 * @property end letzter Tag
 */
data class Period(val start: LocalDate, val end: LocalDate) {
    /**
     * Verbleibende Tage, heute mitgezählt.
     *
     * @param today heutiges Datum
     * @return Anzahl
     */
    fun daysLeft(today: LocalDate) = ChronoUnit.DAYS.between(today, end).toInt() + 1
}

/**
 * Ergebnis eines Schritts bei einer längeren Aufgabe.
 *
 * @property quests Punktestand danach
 * @property progress Fortschritt danach (Schlüssel aus [TaskRules.progressKey] → Schritte und Tag)
 */
data class LongStep(val quests: QuestState, val progress: Map<String, Pair<Int, LocalDate>>)

/** Kurznamen der Wochentage, Montag zuerst. */
val WEEKDAY_SHORT = listOf("Mo", "Di", "Mi", "Do", "Fr", "Sa", "So")

/** Regeln der eigenen Aufgaben. */
object TaskRules {
    /**
     * Stufe eines Blocks. Blöcke speichern weiter „Punkte“ (auch aus dem Wochenplan, 0–999).
     *
     * @param points Punkte des Blocks
     * @return null bei 0, sonst die passende Stufe
     */
    fun levelForPoints(points: Int): TaskLevel? = when {
        points <= 0 -> null
        points <= TaskLevel.Easy.xp -> TaskLevel.Easy
        points <= TaskLevel.Medium.xp -> TaskLevel.Medium
        else -> TaskLevel.Hard
    }

    /**
     * Ob eine Tagesaufgabe an [date] dran ist; längere Aufgaben nie (die haben [periodOn]).
     *
     * @param item Aufgabe
     * @param date Datum
     * @return true, wenn dran
     */
    fun isDueOn(item: TodoItem, date: LocalDate): Boolean = when (val p = item.plan) {
        TaskPlan.Daily -> inWindow(item, date)
        is TaskPlan.Weekdays -> date.dayOfWeek in p.days && inWindow(item, date)
        is TaskPlan.Once -> p.date == date
        is TaskPlan.Span -> false
    }

    /**
     * Täglich und Wochentage: innerhalb von „von“ bis „bis“ und kein Ausnahmetag (ohne Angaben immer).
     *
     * @param item Aufgabe
     * @param date Datum
     * @return true, wenn erlaubt
     */
    private fun inWindow(item: TodoItem, date: LocalDate) =
        (item.from == null || !date.isBefore(item.from)) && (item.to == null || !date.isAfter(item.to)) && date !in item.skip

    /**
     * Zeitraum einer längeren Aufgabe, der [date] enthält.
     *
     * @param item Aufgabe
     * @param date Datum
     * @return null = keiner (vorher, vorbei ohne Wiederholung, keine längere Aufgabe)
     */
    fun periodOn(item: TodoItem, date: LocalDate): Period? {
        val span = item.plan as? TaskPlan.Span ?: return null
        var start = firstStart(span)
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
     * Beginn des ersten Zeitraums; eine Kalenderwoche beginnt am Montag.
     *
     * @param span Zeitplan
     * @return Datum
     */
    private fun firstStart(span: TaskPlan.Span) = if (span.week) span.start.with(DayOfWeek.MONDAY) else span.start

    /**
     * Ob eine Aufgabe nicht mehr kommt: längere ohne laufenden Zeitraum, einmalige in der Vergangenheit oder
     * tägliche/Wochentags-Aufgabe nach ihrem „bis“.
     *
     * @param item Aufgabe
     * @param today heutiges Datum
     * @return true, wenn abgelaufen
     */
    fun isOver(item: TodoItem, today: LocalDate): Boolean = when (val p = item.plan) {
        is TaskPlan.Once -> p.date.isBefore(today)
        is TaskPlan.Span -> periodOn(item, today) == null && !today.isBefore(firstStart(p))
        else -> item.to?.isBefore(today) == true
    }

    /**
     * Schlüssel des Fortschritts in einem Zeitraum (zugleich Teil der Quest-ID).
     *
     * @param item Aufgabe
     * @param period Zeitraum
     * @return Schlüssel
     */
    fun progressKey(item: TodoItem, period: Period) = "${item.id}@${period.start}"

    /**
     * Längere Aufgabe als Quest: gezahlt beim letzten Schritt, zählt zum Wochenbudget.
     *
     * @param item Aufgabe
     * @param period Zeitraum
     * @return Quest
     */
    fun longQuest(item: TodoItem, period: Period) =
        Quest("long:${progressKey(item, period)}", item.name, item.level.longXp, kind = XpKind.Long)

    /**
     * Ein Schritt vor oder zurück: beim letzten Schritt gibt es die XP, ihn zurückzunehmen zieht sie wieder ab.
     *
     * @param item längere Aufgabe
     * @param delta +1 oder −1
     * @param quests Punktestand
     * @param progress Fortschritt aller längeren Aufgaben
     * @param today heutiges Datum
     * @return neuer Stand, null = nichts zu ändern (kein Zeitraum oder schon am Ende)
     */
    fun stepLong(item: TodoItem, delta: Int, quests: QuestState, progress: Map<String, Pair<Int, LocalDate>>, today: LocalDate): LongStep? {
        val period = periodOn(item, today) ?: return null
        val target = (item.plan as TaskPlan.Span).target
        val key = progressKey(item, period)
        val before = progress[key]?.first ?: 0
        val after = (before + delta).coerceIn(0, target)
        if (after == before) return null
        val quest = longQuest(item, period)
        val next = when {
            before < target && after == target -> quests.pay(quest, today)
            before == target && after < target -> quests.unpay(quest, today)
            else -> quests
        }
        return LongStep(next, if (after == 0) progress - key else progress + (key to (after to today)))
    }

    /**
     * Kurztext, wann die Aufgabe dran ist („Mo, Mi, Fr“, „17.12.“, „Woche · 3×“).
     *
     * @param plan Zeitplan
     * @return Text
     */
    fun planLabel(plan: TaskPlan): String = when (plan) {
        TaskPlan.Daily -> "täglich"
        is TaskPlan.Weekdays -> DayOfWeek.entries.filter { it in plan.days }.joinToString(", ") { WEEKDAY_SHORT[it.ordinal] }
        is TaskPlan.Once -> "%02d.%02d.".format(plan.date.dayOfMonth, plan.date.monthValue)
        is TaskPlan.Span -> (if (plan.week) "Woche" else "${plan.days} Tage") +
            (if (plan.target > 1) " · ${plan.target}×" else "") + (if (plan.repeat) " · wiederholt" else "")
    }

    /**
     * „19.12.“
     *
     * @param d Datum
     * @return Text
     */
    private fun short(d: LocalDate) = "%02d.%02d.".format(d.dayOfMonth, d.monthValue)

    /**
     * Zeitplan samt Zeitraum der Aufgabe („täglich · 19.12.–12.02. · ohne 01.01.“). Längere mit n Tagen nennen ihren
     * Beginn, damit gleichnamige auseinanderzuhalten sind.
     *
     * @param item Aufgabe
     * @return Text
     */
    fun taskLabel(item: TodoItem): String {
        val start = (item.plan as? TaskPlan.Span)?.takeIf { !it.week }?.let { "ab ${short(it.start)}" }
        return listOfNotNull(planLabel(item.plan), windowLabel(item) ?: start).joinToString(" · ")
    }

    /**
     * Zeitraum und Ausnahmen bei täglich und Wochentagen.
     *
     * @param item Aufgabe
     * @return Text, null = keine
     */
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

    /**
     * Speicherformat: „d“ täglich, „w1357“ Wochentage (1 = Montag), „o2026-12-17“ einmal,
     * „s2026-12-14,w,7,3,r“ längere Aufgabe.
     *
     * @param plan Zeitplan
     * @return Text
     */
    fun encodeTaskPlan(plan: TaskPlan): String = when (plan) {
        TaskPlan.Daily -> "d"
        is TaskPlan.Weekdays -> "w" + plan.days.map { it.value }.sorted().joinToString("")
        is TaskPlan.Once -> "o${plan.date}"
        is TaskPlan.Span -> "s${plan.start},${if (plan.week) "w" else "n"},${plan.days},${plan.target},${if (plan.repeat) "r" else "-"}"
    }

    /**
     * Liest [encodeTaskPlan].
     *
     * @param text Text, null = alte Zeile ohne Plan
     * @return Zeitplan, bei Unlesbarem täglich
     */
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

    /**
     * Datum aus dem Editor: „17.12.2026“, „17.12.“ (dieses Jahr, schon vorbei = nächstes) oder „2026-12-17“.
     *
     * @param text Eingabe
     * @param today heutiges Datum
     * @return Datum, null = unlesbar
     */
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

    /**
     * Datum für den Editor („17.12.2026“).
     *
     * @param date Datum
     * @return Text
     */
    fun formatTaskDate(date: LocalDate) = "%02d.%02d.%d".format(date.dayOfMonth, date.monthValue, date.year)
}

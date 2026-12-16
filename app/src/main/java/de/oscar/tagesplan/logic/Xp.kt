package de.oscar.tagesplan.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/*
 * XP-System (seit 1.46.0): XP = Fortschritt und Rang (wird nie ausgegeben), Punkte P = Währung für den Shop.
 * Jede Gutschrift steht als [Award] im Protokoll; Rücknahme zieht genau das Gezahlte ab (kein Punkte-Trick mehr).
 * Unendlich XP gibt es nicht: jede Quelle ist je Tag bzw. Woche begrenzt (Budgets, feste Zahl Tagesquests, feste Auto-Punkte).
 */

/** Woher XP kommen; bestimmt das Budget. */
enum class XpKind(val code: Char) {
    /** Aufstehen, Schlafzeit, Mahlzeiten: feste Werte, kein Budget. */
    Auto('a'),
    /** Zufällige Tagesquests und ihr Bonus: feste Zahl je Tag, kein Budget. */
    Daily('d'),
    /** Eigene Aufgaben des Tages und Blöcke mit XP: zusammen [OWN_DAILY_BUDGET] je Tag. */
    Own('o'),
    /** Längere Aufgaben (Woche, mehrere Tage): zusammen [LONG_WEEKLY_BUDGET] je Kalenderwoche. */
    Long('l');

    companion object {
        fun of(c: Char) = entries.firstOrNull { it.code == c } ?: Auto
    }
}

/** Budget eigener Aufgaben (inklusive Blöcke mit XP) je Tag. */
const val OWN_DAILY_BUDGET = 150
/** Budget längerer Aufgaben je Kalenderwoche (Mo–So), gezählt in der Woche des Abschlusses. */
const val LONG_WEEKLY_BUDGET = 300

/** Schwierigkeit eigener Aufgaben und Blöcke: Schwer = 2 × Leicht. Längere Aufgaben bringen [LONG_TASK_FACTOR]-mal so viel. */
enum class TaskLevel(val code: Char, val label: String, val xp: Int) {
    Easy('e', "Leicht", 10),
    Medium('m', "Mittel", 15),
    Hard('h', "Schwer", 20);

    val longXp: Int get() = xp * LONG_TASK_FACTOR

    companion object {
        fun of(c: Char?) = entries.firstOrNull { it.code == c } ?: Easy

        /** Blöcke speichern weiter „Punkte“ (auch aus dem Wochenplan, 0–999): 0 = keine XP, sonst die passende Stufe. */
        fun forPoints(points: Int): TaskLevel? = when {
            points <= 0 -> null
            points <= Easy.xp -> Easy
            points <= Medium.xp -> Medium
            else -> Hard
        }
    }
}

const val LONG_TASK_FACTOR = 3

/**
 * Eine Gutschrift: [base] XP (= Punkte P), dazu [bonus] XP Rückenwind (nur XP, keine Punkte).
 * [id] wie die Quest; am selben Tag höchstens einmal.
 */
data class Award(val id: String, val day: LocalDate, val kind: XpKind, val base: Int, val bonus: Int = 0) {
    val total: Int get() = base + bonus
}

/** So lange bleibt das Protokoll (laufende und letzte Saison, Rückenwind). */
const val AWARD_KEEP_DAYS = 70L

fun List<Award>.trimmed(today: LocalDate): List<Award> = filter { !it.day.isBefore(today.minusDays(AWARD_KEEP_DAYS)) }

/** Noch freies Budget für [kind] an [today]; ohne Budget sehr groß. */
fun budgetLeft(awards: List<Award>, kind: XpKind, today: LocalDate): Int = when (kind) {
    XpKind.Own -> OWN_DAILY_BUDGET - awards.filter { it.kind == XpKind.Own && it.day == today }.sumOf { it.base }
    XpKind.Long -> LONG_WEEKLY_BUDGET - awards.filter { it.kind == XpKind.Long && isoWeek(it.day) == isoWeek(today) }.sumOf { it.base }
    else -> Int.MAX_VALUE
}.coerceAtLeast(0)

// --- Rückenwind: wer Tage verpasst hat, holt schneller auf ---

/** Jeder Tag der laufenden Saison ohne XP legt so viel zurück … */
const val CATCH_UP_PER_DAY = 100
/** … höchstens so viel auf einmal. */
const val CATCH_UP_MAX = 300

/**
 * Rückenwind an [today]: XP, die noch doppelt zählen. Tage der Saison vor heute ohne Gutschrift legen je
 * [CATCH_UP_PER_DAY] zurück (höchstens [CATCH_UP_MAX] auf einmal), verbrauchter Bonus zieht ab.
 */
fun catchUpLeft(awards: List<Award>, today: LocalDate): Int {
    val byDay = awards.groupBy { it.day }
    var bank = 0
    var d = seasonOf(today).start
    while (d.isBefore(today)) {
        val list = byDay[d]
        bank = if (list.isNullOrEmpty()) minOf(CATCH_UP_MAX, bank + CATCH_UP_PER_DAY) else (bank - list.sumOf { it.bonus }).coerceAtLeast(0)
        d = d.plusDays(1)
    }
    return (bank - byDay[today].orEmpty().sumOf { it.bonus }).coerceAtLeast(0)
}

// --- Saisons ---

/** Erste Saison beginnt an diesem Montag; jede dauert [SEASON_DAYS] Tage, also immer volle Kalenderwochen. */
val SEASON_EPOCH: LocalDate = LocalDate.of(2026, 1, 5)
const val SEASON_DAYS = 28

data class Season(val number: Int, val start: LocalDate) {
    val end: LocalDate get() = start.plusDays(SEASON_DAYS - 1L)
    fun contains(d: LocalDate) = !d.isBefore(start) && !d.isAfter(end)
    fun daysLeft(today: LocalDate) = ChronoUnit.DAYS.between(today, end).toInt() + 1
}

fun seasonOf(date: LocalDate): Season {
    val n = Math.floorDiv(ChronoUnit.DAYS.between(SEASON_EPOCH, date), SEASON_DAYS.toLong())
    return Season(n.toInt() + 1, SEASON_EPOCH.plusDays(n * SEASON_DAYS))
}

fun seasonXp(awards: List<Award>, season: Season): Int = awards.filter { season.contains(it.day) }.sumOf { it.total }

/** Beste Kalenderwoche der Saison (XP). */
fun bestWeekXp(awards: List<Award>, season: Season): Int =
    (0 until SEASON_DAYS / 7).maxOf { w ->
        val from = season.start.plusDays(w * 7L)
        awards.filter { !it.day.isBefore(from) && it.day.isBefore(from.plusDays(7)) }.sumOf { it.total }
    }

/** Ränge einer Saison nach ihren XP. Grenzen so, dass Diamant beständig starke, nicht perfekte Tage braucht. */
enum class Rank(val label: String, val minXp: Int) {
    Bronze("Bronze", 0),
    Silver("Silber", 1500),
    Gold("Gold", 3500),
    Platinum("Platin", 6000),
    Diamond("Diamant", 8500);

    val next: Rank? get() = entries.getOrNull(ordinal + 1)

    companion object {
        fun of(xp: Int) = entries.last { xp >= it.minXp }
    }
}

/** Abgeschlossene Saison für die Rückschau. */
data class SeasonResult(val number: Int, val xp: Int, val bestWeek: Int) {
    val rank: Rank get() = Rank.of(xp)
}

fun seasonResult(awards: List<Award>, season: Season) = SeasonResult(season.number, seasonXp(awards, season), bestWeekXp(awards, season))

// --- Stufe über alle Saisons ---

/** Stufe [level], davon [into] von [need] XP bis zur nächsten. */
data class XpLevel(val level: Int, val into: Int, val need: Int)

/** Stufe 2 nach 500 XP, jede weitere 100 XP teurer. */
fun levelFor(xp: Int): XpLevel {
    var level = 1
    var rest = xp.coerceAtLeast(0)
    var need = LEVEL_FIRST_XP
    while (rest >= need) {
        rest -= need
        level++
        need += LEVEL_STEP_XP
    }
    return XpLevel(level, rest, need)
}

const val LEVEL_FIRST_XP = 500
const val LEVEL_STEP_XP = 100

// --- Speicherformat des Protokolls: eine Zeile je Gutschrift ---

private const val SEP = '\u001F'

fun encodeAwards(awards: List<Award>): String =
    awards.joinToString("\n") { listOf(it.day, it.kind.code, it.base, it.bonus, it.id).joinToString(SEP.toString()) }

fun decodeAwards(text: String?): List<Award> = text.orEmpty().lines().mapNotNull { line ->
    val f = line.split(SEP, limit = 5)
    if (f.size < 5) return@mapNotNull null
    runCatching { Award(f[4], LocalDate.parse(f[0]), XpKind.of(f[1].first()), f[2].toInt(), f[3].toInt()) }.getOrNull()
}

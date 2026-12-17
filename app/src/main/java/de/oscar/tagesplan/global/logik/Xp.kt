/*
 * XP-System: XP sind Fortschritt und Rang (werden nie ausgegeben), Punkte P die Währung für den Shop.
 * Jede Gutschrift steht als [Award] im Protokoll ([QuestState.awards]); eine Rücknahme zieht genau das Gezahlte ab.
 * Unendlich XP gibt es nicht: jede Quelle ist je Tag bzw. Woche begrenzt. Saisons, Ränge und Rückenwind werden
 * allein aus dem Protokoll berechnet; gespeichert wird es vom QuestStore.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.RatingRules.isoWeek
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Woher XP kommen; bestimmt das Budget.
 *
 * @property code Buchstabe im Speicherformat (nie ändern)
 */
enum class XpKind(val code: Char) {
    /** Aufstehen, Schlafzeit, Mahlzeiten: feste Werte, kein Budget. */
    Auto('a'),
    /** Extra-Quests bzw. Tagesquests: feste Zahl je Tag, kein Budget. */
    Daily('d'),
    /** Eigene Aufgaben des Tages und Blöcke: zusammen [OWN_DAILY_BUDGET] je Tag. */
    Own('o'),
    /** Längere Aufgaben: zusammen [LONG_WEEKLY_BUDGET] je Kalenderwoche. */
    Long('l'),
}

/** Budget eigener Aufgaben (mit Blöcken) je Tag. */
const val OWN_DAILY_BUDGET = 150

/** Budget längerer Aufgaben je Kalenderwoche (Mo–So), gezählt in der Woche des Abschlusses. */
const val LONG_WEEKLY_BUDGET = 300

/**
 * Eine Gutschrift. Am selben Tag gibt es je [id] höchstens eine.
 *
 * @property id ID der Quest
 * @property day Tag der Gutschrift
 * @property kind Herkunft (Budget)
 * @property base XP und zugleich Punkte P
 * @property bonus XP aus dem Rückenwind (nur XP, keine Punkte)
 */
data class Award(val id: String, val day: LocalDate, val kind: XpKind, val base: Int, val bonus: Int = 0) {
    /** Alle XP dieser Gutschrift. */
    val total: Int get() = base + bonus
}

/** So viele Tage bleibt das Protokoll (laufende und letzte Saison). */
const val AWARD_KEEP_DAYS = 70L

/** Jeder Tag der laufenden Saison ohne XP legt so viel Rückenwind zurück … */
const val CATCH_UP_PER_DAY = 100

/** … höchstens so viel auf einmal. */
const val CATCH_UP_MAX = 300

/** Erste Saison beginnt an diesem Montag; jede dauert [SEASON_DAYS] Tage, also immer volle Kalenderwochen. */
val SEASON_EPOCH: LocalDate = LocalDate.of(2026, 1, 5)

/** Länge einer Saison in Tagen (vier Wochen). */
const val SEASON_DAYS = 28

/**
 * Eine Saison.
 *
 * @property number Nummer ab 1
 * @property start erster Tag (Montag)
 */
data class Season(val number: Int, val start: LocalDate) {
    /** Letzter Tag. */
    val end: LocalDate get() = start.plusDays(SEASON_DAYS - 1L)

    /**
     * Ob [d] in diese Saison fällt.
     *
     * @param d Datum
     * @return true, wenn ja
     */
    fun contains(d: LocalDate) = !d.isBefore(start) && !d.isAfter(end)

    /**
     * Verbleibende Tage, heute mitgezählt.
     *
     * @param today heutiges Datum
     * @return Anzahl
     */
    fun daysLeft(today: LocalDate) = ChronoUnit.DAYS.between(today, end).toInt() + 1
}

/**
 * Ränge einer Saison nach ihren XP. Grenzen so, dass Diamant beständig starke, nicht perfekte Tage braucht.
 *
 * @property label Anzeigename
 * @property minXp XP ab diesem Rang
 */
enum class Rank(val label: String, val minXp: Int) {
    Bronze("Bronze", 0),
    Silver("Silber", 1500),
    Gold("Gold", 3500),
    Platinum("Platin", 6000),
    Diamond("Diamant", 8500);

    /** Nächster Rang, null beim höchsten. */
    val next: Rank? get() = entries.getOrNull(ordinal + 1)
}

/**
 * Abgeschlossene Saison für die Rückschau.
 *
 * @property number Nummer der Saison
 * @property xp XP der Saison
 * @property bestWeek XP der besten Kalenderwoche
 */
data class SeasonResult(val number: Int, val xp: Int, val bestWeek: Int) {
    /** Erreichter Rang. */
    val rank: Rank get() = XpRules.rankOf(xp)
}

/**
 * Stufe über alle Saisons.
 *
 * @property level Stufe ab 1
 * @property into XP innerhalb der Stufe
 * @property need XP bis zur nächsten
 */
data class XpLevel(val level: Int, val into: Int, val need: Int)

/** XP bis Stufe 2. */
const val LEVEL_FIRST_XP = 500

/** Um so viel wird jede weitere Stufe teurer. */
const val LEVEL_STEP_XP = 100

/** Rechnet Budgets, Rückenwind, Saisons und Stufen aus dem Protokoll und kennt sein Speicherformat. */
object XpRules {
    /** Trennzeichen, das in Quest-IDs (auch Blocknamen) nicht vorkommt. */
    private const val SEP = '\u001F'

    /**
     * Protokoll ohne zu alte Einträge.
     *
     * @param awards Protokoll
     * @param today heutiges Datum
     * @return die letzten [AWARD_KEEP_DAYS] Tage
     */
    fun trimmed(awards: List<Award>, today: LocalDate): List<Award> = awards.filter { !it.day.isBefore(today.minusDays(AWARD_KEEP_DAYS)) }

    /**
     * Noch freies Budget.
     *
     * @param awards Protokoll
     * @param kind Herkunft
     * @param today heutiges Datum
     * @return freie XP, ohne Budget [Int.MAX_VALUE]
     */
    fun budgetLeft(awards: List<Award>, kind: XpKind, today: LocalDate): Int = when (kind) {
        XpKind.Own -> OWN_DAILY_BUDGET - awards.filter { it.kind == XpKind.Own && it.day == today }.sumOf { it.base }
        XpKind.Long -> LONG_WEEKLY_BUDGET - awards.filter { it.kind == XpKind.Long && isoWeek(it.day) == isoWeek(today) }.sumOf { it.base }
        else -> Int.MAX_VALUE
    }.coerceAtLeast(0)

    /**
     * Rückenwind: XP, die noch doppelt zählen, damit verpasste Tage aufholbar sind. Tage der Saison vor heute ohne
     * Gutschrift legen je [CATCH_UP_PER_DAY] zurück, verbrauchter Bonus zieht ab.
     *
     * @param awards Protokoll
     * @param today heutiges Datum
     * @return freier Rückenwind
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

    /**
     * Saison eines Datums.
     *
     * @param date Datum
     * @return Saison
     */
    fun seasonOf(date: LocalDate): Season {
        val n = Math.floorDiv(ChronoUnit.DAYS.between(SEASON_EPOCH, date), SEASON_DAYS.toLong())
        return Season(n.toInt() + 1, SEASON_EPOCH.plusDays(n * SEASON_DAYS))
    }

    /**
     * XP einer Saison.
     *
     * @param awards Protokoll
     * @param season Saison
     * @return Summe mit Rückenwind
     */
    fun seasonXp(awards: List<Award>, season: Season): Int = awards.filter { season.contains(it.day) }.sumOf { it.total }

    /**
     * Beste Kalenderwoche einer Saison.
     *
     * @param awards Protokoll
     * @param season Saison
     * @return XP dieser Woche
     */
    fun bestWeekXp(awards: List<Award>, season: Season): Int = (0 until SEASON_DAYS / 7).maxOf { w ->
        val from = season.start.plusDays(w * 7L)
        awards.filter { !it.day.isBefore(from) && it.day.isBefore(from.plusDays(7)) }.sumOf { it.total }
    }

    /**
     * Rückschau einer Saison.
     *
     * @param awards Protokoll
     * @param season Saison
     * @return Ergebnis
     */
    fun seasonResult(awards: List<Award>, season: Season) = SeasonResult(season.number, seasonXp(awards, season), bestWeekXp(awards, season))

    /**
     * Rang zu XP.
     *
     * @param xp XP der Saison
     * @return Rang
     */
    fun rankOf(xp: Int): Rank = Rank.entries.last { xp >= it.minXp }

    /**
     * Stufe über alle Saisons.
     *
     * @param xp alle XP
     * @return Stufe mit Fortschritt
     */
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

    /**
     * Speicherformat: eine Zeile je Gutschrift.
     *
     * @param awards Protokoll
     * @return Text
     */
    fun encodeAwards(awards: List<Award>): String =
        awards.joinToString("\n") { listOf(it.day, it.kind.code, it.base, it.bonus, it.id).joinToString(SEP.toString()) }

    /**
     * Liest [encodeAwards]; kaputte Zeilen fallen weg.
     *
     * @param text Text, null = noch nichts
     * @return Protokoll
     */
    fun decodeAwards(text: String?): List<Award> = text.orEmpty().lines().mapNotNull { line ->
        val f = line.split(SEP, limit = 5)
        if (f.size < 5) return@mapNotNull null
        runCatching {
            Award(f[4], LocalDate.parse(f[0]), XpKind.entries.firstOrNull { it.code == f[1].first() } ?: XpKind.Auto, f[2].toInt(), f[3].toInt())
        }.getOrNull()
    }
}

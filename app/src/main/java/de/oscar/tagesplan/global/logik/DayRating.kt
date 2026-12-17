/*
 * Berechnung von Tagesbewertung, Note und Streak.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.RatingRules.STREAK_THRESHOLD
import de.oscar.tagesplan.global.logik.RatingRules.gradeFor
import de.oscar.tagesplan.global.logik.WakeRules.SLEEP_ZERO_MINUTES
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_FULL_MINUTES
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_HALF_MINUTES
import java.time.LocalDate
import java.time.temporal.IsoFields
import kotlin.math.roundToInt

/** Noten der Tagesbewertung. */
enum class Grade { S, A, B, C }

/**
 * Was die App über einen Tag weiß. [minutesLate] und [sleepScreenMinutes] kommen vom Wecker (null = nicht erfasst,
 * z. B. Wecker aus). [blocksTotal]: Blöcke mit „Erledigt“-Knopf im Plan des Tages, [blocksDone] davon abgehakt.
 *
 * @property minutesLate Minuten nach der Weckzeit
 * @property sleepScreenMinutes Bildschirm-Minuten in der Schlafzeit
 * @property blocksTotal Zahl der Blöcke mit Punkten
 * @property blocksDone davon abgehakt
 * @property questsDone erledigte Quests
 */
data class DayInput(
    val minutesLate: Long? = null,
    val sleepScreenMinutes: Long? = null,
    val blocksTotal: Int = 0,
    val blocksDone: Int = 0,
    val questsDone: Int = 0,
)

/**
 * Ergebnis mit Aufschlüsselung. [rhythmMeasured] false: Rhythmus nicht erfasst, geschätzt aus dem Block-Anteil.
 *
 * @property rhythm Punkte für den Rhythmus
 * @property blocks Blöcke mit Punkten
 * @property bonus Bonus für Quests
 * @property rhythmMeasured false = Rhythmus nur geschätzt
 */
data class DayRating(val rhythm: Int, val blocks: Int, val bonus: Int, val rhythmMeasured: Boolean) {
    val total: Int get() = (rhythm + blocks + bonus).coerceIn(0, 100)
    val grade: Grade get() = gradeFor(total)
    val passed: Boolean get() = total >= STREAK_THRESHOLD
}

/**
 * Streak-Stand: [count] geschaffte Tage in Folge, zuletzt bewerteter Tag, Woche des letzten Schonfalls („2026-W51“).
 *
 * @property count Anzahl
 * @property lastRated zuletzt bewerteter Tag
 * @property graceWeek Woche, in der der Schonfall verbraucht wurde
 */
data class Streak(val count: Int = 0, val lastRated: LocalDate? = null, val graceWeek: String? = null)

/** Berechnung von Tagesbewertung, Note und Streak. */
object RatingRules {
    /** Rhythmus (pünktlich aufgestanden, Schlafenszeit eingehalten), der größte Teil. */
    const val RATING_RHYTHM_MAX = 55

    /** Anteil der abgehakten Blöcke des Tagesplans. */
    const val RATING_BLOCKS_MAX = 30

    /** Quests sind nur Bonus (nie Abzug): so viel je erledigte Quest, höchstens [RATING_QUEST_BONUS_MAX]. */
    const val RATING_QUEST_BONUS_PER_QUEST = 5

    /** Höchstens so viele Punkte bringen Quests zusätzlich */
    const val RATING_QUEST_BONUS_MAX = 15

    /** Ab so vielen Punkten gilt der Tag als geschafft (Streak +1). */
    const val STREAK_THRESHOLD = 70

    /** Notengrenzen: ab diesem Wert gilt die Note. */
    const val GRADE_S_MIN = 90

    /** Ab dieser Punktzahl Note A */
    const val GRADE_A_MIN = 80

    /** Ab dieser Punktzahl Note B */
    const val GRADE_B_MIN = 70

    /** Rückwirkend werden höchstens so viele Tage nachgeholt (wer länger weg war, beginnt die Streak neu). */
    const val RATING_CATCH_UP_DAYS = 30

    /** Aufstehen gilt bis so viele Minuten nach dem Wecker als pünktlich, bis [WAKE_HALF_MINUTES] halb. */
    private const val RHYTHM_WAKE_FULL = WAKE_FULL_MINUTES

    /**
     * Note zu einer Punktzahl.
     *
     * @param total Punktzahl bzw. Summe
     * @return Note
     */
    fun gradeFor(total: Int): Grade = when {
        total >= GRADE_S_MIN -> Grade.S
        total >= GRADE_A_MIN -> Grade.A
        total >= GRADE_B_MIN -> Grade.B
        else -> Grade.C
    }

    /**
     * Anteil 0..1 fürs Aufstehen: pünktlich voll, bis [WAKE_HALF_MINUTES] halb, danach nichts (wie die Aufsteh-Punkte).
     *
     * @param minutesLate Minuten nach der Weckzeit
     * @return Anteil 0 bis 1
     */
    fun wakeShare(minutesLate: Long): Double = when {
        minutesLate <= RHYTHM_WAKE_FULL -> 1.0
        minutesLate <= WAKE_HALF_MINUTES -> 0.5
        else -> 0.0
    }

    /**
     * Anteil 0..1 für die Schlafzeit: jede Minute Bildschirm zieht ab, ab [SLEEP_ZERO_MINUTES] nichts (wie die Schlaf-Punkte).
     *
     * @param screenMinutes Minuten mit eingeschaltetem Bildschirm
     * @return Anteil 0 bis 1
     */
    fun sleepShare(screenMinutes: Long): Double = 1.0 - screenMinutes.coerceIn(0, SLEEP_ZERO_MINUTES).toDouble() / SLEEP_ZERO_MINUTES

    /**
     * Rating 0..100. Rhythmus: Mittel der erfassten Teile × [RATING_RHYTHM_MAX]; ist nichts erfasst, zählt ersatzweise der
     * Block-Anteil (sonst wäre ohne Wecker nie eine Streak möglich). Blöcke: Anteil × [RATING_BLOCKS_MAX] (keine Blöcke = 0).
     * Quests: nur Bonus. Ohne Quests also höchstens 85.
     *
     * @param input aktuelle Eingabe
     * @return Bewertung mit Aufschlüsselung
     */
    fun rateDay(input: DayInput): DayRating {
        val blockShare = if (input.blocksTotal > 0) input.blocksDone.coerceIn(0, input.blocksTotal).toDouble() / input.blocksTotal else 0.0
        val parts = listOfNotNull(input.minutesLate?.let(::wakeShare), input.sleepScreenMinutes?.let(::sleepShare))
        val rhythmShare = if (parts.isEmpty()) blockShare else parts.average()
        return DayRating(
            rhythm = (rhythmShare * RATING_RHYTHM_MAX).roundToInt(),
            blocks = (blockShare * RATING_BLOCKS_MAX).roundToInt(),
            bonus = (input.questsDone.coerceAtLeast(0) * RATING_QUEST_BONUS_PER_QUEST).coerceAtMost(RATING_QUEST_BONUS_MAX),
            rhythmMeasured = parts.isNotEmpty(),
        )
    }

    /**
     * Woche eines Tages nach ISO (Montag bis Sonntag).
     *
     * @param day betroffener Tag
     * @return Text wie „2026-W05“
     */
    fun isoWeek(day: LocalDate): String = "%d-W%02d".format(day.get(IsoFields.WEEK_BASED_YEAR), day.get(IsoFields.WEEK_OF_WEEK_BASED_YEAR))

    /**
     * Ein bewerteter Tag: ab [STREAK_THRESHOLD] +1. Darunter greift einmal pro Woche automatisch der Schonfall
     * (Streak bleibt, steigt aber nicht); sonst zurück auf 0.
     *
     * @param day betroffener Tag
     * @param total Punktzahl bzw. Summe
     * @return neuer Streak-Stand
     */
    fun Streak.after(day: LocalDate, total: Int): Streak = when {
        total >= STREAK_THRESHOLD -> copy(count = count + 1, lastRated = day)
        graceWeek != isoWeek(day) && count > 0 -> copy(lastRated = day, graceWeek = isoWeek(day))
        else -> copy(count = 0, lastRated = day)
    }

    /**
     * Tage, die noch bewertet werden müssen: nach [lastRated] bis gestern (höchstens [RATING_CATCH_UP_DAYS]); beim ersten Mal nur gestern.
     *
     * @param lastRated zuletzt bewerteter Tag
     * @param today heutiges Datum
     * @return Tage in zeitlicher Reihenfolge
     */
    fun daysToRate(lastRated: LocalDate?, today: LocalDate): List<LocalDate> {
        val yesterday = today.minusDays(1)
        val first = maxOf(lastRated?.plusDays(1) ?: yesterday, today.minusDays(RATING_CATCH_UP_DAYS.toLong()))
        return generateSequence(first) { it.plusDays(1) }.takeWhile { !it.isAfter(yesterday) }.toList()
    }
}

/*
 * Speichert den Stand aus QuestState.kt (Punkte, XP, Protokoll, erledigte Quests) und abgeschlossene Saisons.
 */
package de.oscar.tagesplan.global.daten

import de.oscar.tagesplan.global.logik.XpRules.seasonResult
import de.oscar.tagesplan.global.logik.XpRules.seasonOf
import de.oscar.tagesplan.global.logik.XpRules.encodeAwards
import de.oscar.tagesplan.global.logik.XpRules.decodeAwards
import de.oscar.tagesplan.global.logik.SeasonResult
import android.content.Context
import de.oscar.tagesplan.global.logik.QuestState
import java.time.LocalDate

/**
 * Speichert Punkte, XP, das Protokoll, erledigte Quests und abgeschlossene Saisons lokal auf dem Handy.
 *
 * @param context Android-Context
 */
class QuestStore(context: Context) {
    private val prefs = context.getSharedPreferences("quests", Context.MODE_PRIVATE)

    /**
     * Lädt Punktestand und erledigte Quests.
     *
     * @return aktueller Stand
     */
    fun load() = QuestState(
        points = prefs.getInt("points", 0),
        day = prefs.getString("day", null)?.let(LocalDate::parse),
        done = prefs.getStringSet("done", null).orEmpty().toSet(),
        xp = prefs.getInt("xp", 0),
        awards = decodeAwards(prefs.getString("awards", null)),
    )

    /**
     * Speichert den Stand und den Tagesverlauf.
     *
     * @param state Punktestand, der gespeichert wird
     */
    fun save(state: QuestState) {
        // Verlauf der letzten Tage, damit das Tages-Rating auch rückwirkend (App erst am nächsten Morgen offen) rechnen kann.
        val history = history().let { h -> state.day?.let { h + (it to state.done) } ?: h }
            .filterKeys { state.day == null || !it.isBefore(state.day.minusDays(HISTORY_DAYS)) }
        prefs.edit()
            .putInt("points", state.points)
            .putInt("xp", state.xp)
            .putString("awards", encodeAwards(state.awards))
            .putString("day", state.day?.toString())
            .putStringSet("done", state.done)
            .putString("history", history.entries.joinToString("\n") { (d, ids) -> d.toString() + SEP + ids.joinToString(SEP) })
            .apply()
        recordSeasons(state, LocalDate.now())
    }

    /**
     * Abgeschlossene Saisons, in denen es XP gab.
     *
     * @return neueste zuerst
     */
    fun seasons(): List<SeasonResult> = prefs.getString("seasons", null).orEmpty().lines().mapNotNull { line ->
        val f = line.split(',')
        runCatching { SeasonResult(f[0].toInt(), f[1].toInt(), f[2].toInt()) }.getOrNull()
    }.sortedByDescending { it.number }

    /** Bis zu welcher Saison die Rückschau gesehen ist; beim ersten Start die laufende, damit nichts Altes erscheint. */
    var seasonSeen: Int
        get() = prefs.getInt("seasonSeen", 0).takeIf { it > 0 } ?: seasonOf(LocalDate.now()).number.also { seasonSeen = it }
        set(v) = prefs.edit().putInt("seasonSeen", v).apply()

    /**
     * Vergangene Saisons festhalten (einmal je Saison), bevor das Protokoll gekürzt ist.
     *
     * @param state aktueller Punktestand samt Protokoll
     * @param today heutiges Datum
     */
    private fun recordSeasons(state: QuestState, today: LocalDate) {
        val current = seasonOf(today)
        val known = seasons().map { it.number }.toSet()
        val finished = state.awards.map { seasonOf(it.day) }.distinct().filter { it.number < current.number && it.number !in known }
        if (finished.isEmpty()) return
        val all = seasons() + finished.map { seasonResult(state.awards, it) }
        prefs.edit().putString("seasons", all.joinToString("\n") { "${it.number},${it.xp},${it.bestWeek}" }).apply()
    }

    /**
     * Erledigte Quest-IDs je Tag (heute und die letzten Tage).
     *
     * @return Quest-IDs je Datum
     */
    fun history(): Map<LocalDate, Set<String>> = prefs.getString("history", null).orEmpty().lines().mapNotNull { line ->
        val parts = line.split(SEP)
        runCatching { LocalDate.parse(parts[0]) }.getOrNull()?.let { it to parts.drop(1).filter(String::isNotEmpty).toSet() }
    }.toMap() + load().let { s -> s.day?.let { mapOf(it to s.done) }.orEmpty() }

    /** Konstanten des Speicherformats. */
    private companion object {
        const val HISTORY_DAYS = 35L
        const val SEP = "\u001F" // Trennzeichen, das in Quest-IDs (auch Blocknamen) nicht vorkommt
    }
}

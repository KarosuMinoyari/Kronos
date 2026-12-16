package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.QuestState
import de.oscar.tagesplan.logic.SeasonResult
import de.oscar.tagesplan.logic.decodeAwards
import de.oscar.tagesplan.logic.encodeAwards
import de.oscar.tagesplan.logic.seasonOf
import de.oscar.tagesplan.logic.seasonResult
import java.time.LocalDate

/** Speichert Punkte, XP, das Protokoll der Gutschriften, erledigte Quests und abgeschlossene Saisons lokal auf dem Handy. */
class QuestStore(context: Context) {
    private val prefs = context.getSharedPreferences("quests", Context.MODE_PRIVATE)

    fun load() = QuestState(
        points = prefs.getInt("points", 0),
        day = prefs.getString("day", null)?.let(LocalDate::parse),
        done = prefs.getStringSet("done", null).orEmpty().toSet(),
        xp = prefs.getInt("xp", 0),
        awards = decodeAwards(prefs.getString("awards", null)),
    )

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

    /** Erledigte Quest-IDs je Tag (heute und die letzten Tage). */
    fun history(): Map<LocalDate, Set<String>> = prefs.getString("history", null).orEmpty().lines().mapNotNull { line ->
        val parts = line.split(SEP)
        runCatching { LocalDate.parse(parts[0]) }.getOrNull()?.let { it to parts.drop(1).filter(String::isNotEmpty).toSet() }
    }.toMap() + load().let { s -> s.day?.let { mapOf(it to s.done) }.orEmpty() }

    /** Abgeschlossene Saisons mit XP, neueste zuerst (nur solche, in denen es XP gab). */
    fun seasons(): List<SeasonResult> = prefs.getString("seasons", null).orEmpty().lines().mapNotNull { line ->
        val f = line.split(',')
        runCatching { SeasonResult(f[0].toInt(), f[1].toInt(), f[2].toInt()) }.getOrNull()
    }.sortedByDescending { it.number }

    /** Rückschau der letzten Saison schon gesehen (Nummer); beim ersten Start die laufende, damit nichts Altes erscheint. */
    var seasonSeen: Int
        get() = prefs.getInt("seasonSeen", 0).takeIf { it > 0 } ?: seasonOf(LocalDate.now()).number.also { seasonSeen = it }
        set(v) = prefs.edit().putInt("seasonSeen", v).apply()

    /** Vergangene Saisons aus dem Protokoll festhalten, bevor es gekürzt wird (einmal je Saison). */
    private fun recordSeasons(state: QuestState, today: LocalDate) {
        val current = seasonOf(today)
        val known = seasons().map { it.number }.toSet()
        val finished = state.awards.map { seasonOf(it.day) }.distinct().filter { it.number < current.number && it.number !in known }
        if (finished.isEmpty()) return
        val all = seasons() + finished.map { seasonResult(state.awards, it) }
        prefs.edit().putString("seasons", all.joinToString("\n") { "${it.number},${it.xp},${it.bestWeek}" }).apply()
    }

    private companion object {
        const val HISTORY_DAYS = 35L
        const val SEP = "\u001F" // Trennzeichen, das in Quest-IDs (auch Blocknamen) nicht vorkommt
    }
}

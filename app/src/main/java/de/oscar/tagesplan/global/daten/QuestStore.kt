/*
 * Speichert Punkte und erledigte Quests.
 */
package de.oscar.tagesplan.global.daten

import android.content.Context
import de.oscar.tagesplan.global.logik.QuestState
import java.time.LocalDate

/** Speichert Punkte und erledigte Quests lokal auf dem Handy. */
class QuestStore(context: Context) {
    private val prefs = context.getSharedPreferences("quests", Context.MODE_PRIVATE)

    fun load() = QuestState(
        points = prefs.getInt("points", 0),
        day = prefs.getString("day", null)?.let(LocalDate::parse),
        done = prefs.getStringSet("done", null).orEmpty().toSet(),
    )

    fun save(state: QuestState) {
        // Verlauf der letzten Tage, damit das Tages-Rating auch rückwirkend (App erst am nächsten Morgen offen) rechnen kann.
        val history = history().let { h -> state.day?.let { h + (it to state.done) } ?: h }
            .filterKeys { state.day == null || !it.isBefore(state.day.minusDays(HISTORY_DAYS)) }
        prefs.edit()
            .putInt("points", state.points)
            .putString("day", state.day?.toString())
            .putStringSet("done", state.done)
            .putString("history", history.entries.joinToString("\n") { (d, ids) -> d.toString() + SEP + ids.joinToString(SEP) })
            .apply()
    }

    /** Erledigte Quest-IDs je Tag (heute und die letzten Tage). */
    fun history(): Map<LocalDate, Set<String>> = prefs.getString("history", null).orEmpty().lines().mapNotNull { line ->
        val parts = line.split(SEP)
        runCatching { LocalDate.parse(parts[0]) }.getOrNull()?.let { it to parts.drop(1).filter(String::isNotEmpty).toSet() }
    }.toMap() + load().let { s -> s.day?.let { mapOf(it to s.done) }.orEmpty() }

    private companion object {
        const val HISTORY_DAYS = 35L
        const val SEP = "\u001F" // Trennzeichen, das in Quest-IDs (auch Blocknamen) nicht vorkommt
    }
}

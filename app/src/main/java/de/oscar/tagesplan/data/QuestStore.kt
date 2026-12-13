package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.QuestState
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
        prefs.edit()
            .putInt("points", state.points)
            .putString("day", state.day?.toString())
            .putStringSet("done", state.done)
            .apply()
    }
}

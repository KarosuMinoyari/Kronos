package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.DishSort
import de.oscar.tagesplan.logic.QuestSort
import de.oscar.tagesplan.logic.TodoSort
import de.oscar.tagesplan.logic.enumOr

/** Gewählte Sortierungen (SharedPreferences „view“). Unbekannte Werte fallen auf den Standard zurück. */
class ViewStore(context: Context) {
    private val prefs = context.getSharedPreferences("view", Context.MODE_PRIVATE)
    private fun put(key: String, value: Enum<*>) = prefs.edit().putString(key, value.name).apply()

    var todoSort: TodoSort get() = enumOr(prefs.getString("todoSort", null), TodoSort.Own); set(v) = put("todoSort", v)
    // Standard seit 1.17.1: erledigte Quests unten (Offen zuerst); „Standard“ = bleiben an ihrem Platz.
    var questSort: QuestSort get() = enumOr(prefs.getString("questSort", null), QuestSort.Open); set(v) = put("questSort", v)
    var dishSort: DishSort get() = enumOr(prefs.getString("dishSort", null), DishSort.Ready); set(v) = put("dishSort", v)
}

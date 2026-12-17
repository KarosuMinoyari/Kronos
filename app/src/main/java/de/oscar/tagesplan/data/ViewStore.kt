package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.CalendarSpan
import de.oscar.tagesplan.logic.DishSort
import de.oscar.tagesplan.logic.QuestSort
import de.oscar.tagesplan.logic.TodoSort
import de.oscar.tagesplan.logic.enumOr
import de.oscar.tagesplan.logic.SwapStyle
import de.oscar.tagesplan.logic.decodePerPhase
import de.oscar.tagesplan.logic.encodePerPhase
import de.oscar.tagesplan.logic.pickSwapStyle

/** Gewählte Sortierungen (SharedPreferences „view“). Unbekannte Werte fallen auf den Standard zurück. */
class ViewStore(context: Context) {
    private val prefs = context.getSharedPreferences("view", Context.MODE_PRIVATE)
    private fun put(key: String, value: Enum<*>) = prefs.edit().putString(key, value.name).apply()

    var todoSort: TodoSort get() = enumOr(prefs.getString("todoSort", null), TodoSort.Own); set(v) = put("todoSort", v)
    // Standard seit 1.17.1: erledigte Quests unten (Offen zuerst); „Standard“ = bleiben an ihrem Platz.
    var questSort: QuestSort get() = enumOr(prefs.getString("questSort", null), QuestSort.Open); set(v) = put("questSort", v)
    var dishSort: DishSort get() = enumOr(prefs.getString("dishSort", null), DishSort.Ready); set(v) = put("dishSort", v)

    /** Sperrbildschirm-Karte: true = nach oben wischen schließt, false = zur Seite (Standard). */
    var lockSwipeUp: Boolean get() = prefs.getBoolean("lockSwipeUp", false); set(v) = prefs.edit().putBoolean("lockSwipeUp", v).apply()

    /** Zuletzt gewählte Seite der Küche (Übersicht, Rezepte, Vorrat). */
    /** Ansicht des Kalenders: Tag, 3 Tage oder Woche. */
    var calendarSpan: CalendarSpan get() = enumOr(prefs.getString("calendarSpan", null), CalendarSpan.Day); set(v) = put("calendarSpan", v)

    var kitchenPage: Int get() = prefs.getInt("kitchenPage", 0); set(v) = prefs.edit().putInt("kitchenPage", v).apply()

    /** Fester Übergang beim Blockwechsel; null = Zufall (Standard). */
    var swapFixed: SwapStyle?
        get() = prefs.getString("swapFixed", null)?.let { n -> SwapStyle.entries.firstOrNull { it.name == n } }
        set(v) = prefs.edit().putString("swapFixed", v?.name).apply()

    /** Eigener Übergang je Phase (Blockname). */
    var swapPerPhase: Map<String, SwapStyle>
        get() = decodePerPhase(prefs.getString("swapPerPhase", null))
        set(v) = prefs.edit().putString("swapPerPhase", encodePerPhase(v)).apply()

    fun swapStyleFor(title: String, seed: Long): SwapStyle = pickSwapStyle(swapFixed, swapPerPhase, title, seed)
}

package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.DEFAULT_READY_THRESHOLD
import de.oscar.tagesplan.logic.DefaultKitchenReminder
import de.oscar.tagesplan.logic.DinnerChoice
import de.oscar.tagesplan.logic.Dish
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.decodeDishes
import de.oscar.tagesplan.logic.decodePantry
import de.oscar.tagesplan.logic.dinnerOn
import de.oscar.tagesplan.logic.encodeDishes
import de.oscar.tagesplan.logic.encodePantry
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.parseClock
import de.oscar.tagesplan.logic.shoppingList
import java.time.LocalDate
import java.time.LocalTime

/** Küche: Vorrat, Rezepte (seit 1.32.0 ohne eingebaute Beispiele), Schwelle, Erinnerungen, Gericht für den Abend, zuletzt gekocht. */
class KitchenStore(context: Context) {
    private val prefs = context.getSharedPreferences("kitchen", Context.MODE_PRIVATE)

    var pantry: List<Ingredient>
        get() = prefs.getString("pantry", null)?.let(::decodePantry).orEmpty()
        set(v) = prefs.edit().putString("pantry", encodePantry(v)).apply()

    var dishes: List<Dish>
        get() = prefs.getString("dishes", null)?.let(::decodeDishes).orEmpty()
        set(v) = prefs.edit().putString("dishes", encodeDishes(v)).apply()

    var threshold: Int
        get() = prefs.getInt("threshold", DEFAULT_READY_THRESHOLD)
        set(v) = prefs.edit().putInt("threshold", v).apply()

    var reminderOn: Boolean
        get() = prefs.getBoolean("reminderOn", true)
        set(v) = prefs.edit().putBoolean("reminderOn", v).apply()

    var reminderAt: LocalTime
        get() = prefs.getString("reminderAt", null)?.let(::parseClock) ?: DefaultKitchenReminder
        set(v) = prefs.edit().putString("reminderAt", formatClock(v)).apply()

    /** Benachrichtigung, sobald eine Standardsache unter ihre Mindestmenge fällt (Optionen → Küche). */
    var lowAlertOn: Boolean
        get() = prefs.getBoolean("lowAlertOn", true)
        set(v) = prefs.edit().putBoolean("lowAlertOn", v).apply()

    /** Zuletzt als gekocht eingetragen: Rezeptname und Tag. */
    var lastCooked: Pair<String, LocalDate>?
        get() {
            val name = prefs.getString("cooked", null) ?: return null
            val day = prefs.getString("cookedDay", null)?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return null
            return name to day
        }
        set(v) = prefs.edit().putString("cooked", v?.first).putString("cookedDay", v?.second?.toString()).apply()

    var dinner: DinnerChoice?
        get() {
            val id = prefs.getString("dinner", null) ?: return null
            val day = prefs.getString("dinnerDay", null)?.let(LocalDate::parse) ?: return null
            return DinnerChoice(id, day)
        }
        set(v) = prefs.edit().putString("dinner", v?.dishId).putString("dinnerDay", v?.day?.toString()).apply()

    fun shopping(day: LocalDate = LocalDate.now()): List<Ingredient> {
        val d = dishes
        return shoppingList(d, pantry, threshold, dinnerOn(dinner, d, day))
    }
}

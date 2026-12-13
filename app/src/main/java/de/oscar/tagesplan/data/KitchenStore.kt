package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.DEFAULT_READY_THRESHOLD
import de.oscar.tagesplan.logic.DefaultKitchenReminder
import de.oscar.tagesplan.logic.DinnerChoice
import de.oscar.tagesplan.logic.Dish
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.SampleDishes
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

/** Küche: Vorrat, Gerichte (ohne Eintrag: Beispielgerichte), Schwelle, Erinnerung, Gericht für den Abend. */
class KitchenStore(context: Context) {
    private val prefs = context.getSharedPreferences("kitchen", Context.MODE_PRIVATE)

    var pantry: List<Ingredient>
        get() = prefs.getString("pantry", null)?.let(::decodePantry).orEmpty()
        set(v) = prefs.edit().putString("pantry", encodePantry(v)).apply()

    var dishes: List<Dish>
        get() = prefs.getString("dishes", null)?.let(::decodeDishes) ?: SampleDishes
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

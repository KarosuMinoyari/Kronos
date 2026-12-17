package de.oscar.tagesplan.data

import de.oscar.tagesplan.logic.Facts
import de.oscar.tagesplan.logic.decodeNames
import de.oscar.tagesplan.logic.encodeNames
import de.oscar.tagesplan.logic.decodeFacts
import de.oscar.tagesplan.logic.encodeFacts
import de.oscar.tagesplan.R
import de.oscar.tagesplan.logic.DEFAULT_BUDGET_CENTS
import de.oscar.tagesplan.logic.DEFAULT_KCAL_GOAL
import de.oscar.tagesplan.logic.DEFAULT_AVERAGE_DAYS
import de.oscar.tagesplan.logic.DefaultRecapTime
import de.oscar.tagesplan.logic.Food
import de.oscar.tagesplan.logic.parseNutritionTable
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
import de.oscar.tagesplan.logic.COOKED_KEEP_DAYS
import de.oscar.tagesplan.logic.CookedMeal
import de.oscar.tagesplan.logic.Nutrient
import de.oscar.tagesplan.logic.decodeCooked
import de.oscar.tagesplan.logic.decodeNutrientRefs
import de.oscar.tagesplan.logic.encodeCooked
import de.oscar.tagesplan.logic.encodeNutrientRefs
import java.time.LocalDate
import java.time.LocalTime

/** Küche: Vorrat, Rezepte (seit 1.32.0 ohne eingebaute Beispiele), Schwelle, Erinnerungen, Gericht für den Abend, zuletzt gekocht. */
class KitchenStore(context: Context) {
    private val prefs = context.getSharedPreferences("kitchen", Context.MODE_PRIVATE)

    var pantry: List<Ingredient>
        get() = prefs.getString("pantry", null)?.let(::decodePantry).orEmpty()
        set(v) {
            val edit = prefs.edit()
            // Erste Änderung des Tages: den Stand davor als „heute früh“ festhalten.
            val today = LocalDate.now().toString()
            if (prefs.getString("dayStartDay", null) != today) {
                edit.putString("dayStartDay", today).putString("dayStart", prefs.getString("pantry", ""))
            }
            edit.putString("pantry", encodePantry(v)).apply()
        }

    /** Vorrat, wie er am Anfang des Tages war (ohne Änderung heute: der jetzige). */
    val dayStart: List<Ingredient>
        get() = if (prefs.getString("dayStartDay", null) != LocalDate.now().toString()) pantry
        else prefs.getString("dayStart", null)?.let(::decodePantry).orEmpty()

    var dishes: List<Dish>
        get() = prefs.getString("dishes", null)?.let(::decodeDishes).orEmpty()
        set(v) = prefs.edit().putString("dishes", encodeDishes(v)).apply()

    /** Ganze Küchenfunktion an/aus (erster Schalter in Optionen → Küche, Standard an). */
    var kitchenOn: Boolean
        get() = prefs.getBoolean("kitchenOn", true)
        set(v) = prefs.edit().putBoolean("kitchenOn", v).apply()

    /** Währungszeichen für alle Preise der Küche. */
    var currency: String
        get() = prefs.getString("currency", null) ?: "€"
        set(v) = prefs.edit().putString("currency", v).apply()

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

    /** Nährwerte im Koch-Tab zeigen (Optionen → Küche, Standard an). */
    var nutritionOn: Boolean
        get() = prefs.getBoolean("nutritionOn", true)
        set(v) = prefs.edit().putBoolean("nutritionOn", v).apply()

    /** Tagesrichtwerte je Nährstoff (nur geänderte gespeichert, sonst [Nutrient.dailyDefault]). */
    var nutrientRefs: Map<Nutrient, Double>
        get() = Nutrient.entries.associateWith { it.dailyDefault } + decodeNutrientRefs(prefs.getStringSet("nutrientRefs", null).orEmpty())
        set(v) = prefs.edit().putStringSet("nutrientRefs", encodeNutrientRefs(v.filter { (n, x) -> x != n.dailyDefault })).apply()

    /** Als gekocht eingetragene Mahlzeiten mit den verwendeten Mengen ([COOKED_KEEP_DAYS] Tage). */
    var cookedMeals: List<CookedMeal>
        get() = prefs.getString("cookedMeals", null)?.let(::decodeCooked).orEmpty()
        set(v) = prefs.edit().putString("cookedMeals", encodeCooked(v)).apply()

    fun addCooked(meal: CookedMeal) {
        cookedMeals = cookedMeals.filter { it.day.isAfter(meal.day.minusDays(COOKED_KEEP_DAYS)) } + meal
    }

    /** Eigene Nährwerte je Zutat (je 100 g), Schlüssel [factsKey]. */
    var facts: Map<String, Facts>
        get() = prefs.getString("facts", null)?.let(::decodeFacts).orEmpty()
        set(v) = prefs.edit().putString("facts", encodeFacts(v)).apply()

    var kcalGoal: Int
        get() = prefs.getInt("kcalGoal", DEFAULT_KCAL_GOAL)
        set(v) = prefs.edit().putInt("kcalGoal", v).apply()

    var recapAt: LocalTime
        get() = prefs.getString("recapAt", null)?.let(::parseClock) ?: DefaultRecapTime
        set(v) = prefs.edit().putString("recapAt", formatClock(v)).apply()

    var averageDays: Int
        get() = prefs.getInt("averageDays", DEFAULT_AVERAGE_DAYS)
        set(v) = prefs.edit().putInt("averageDays", v).apply()

    /** Monatsbudget fürs Essen in Cent (Standard 450; Optionen → Küche) und die Warnung bei 80 %. */
    var budgetCents: Int
        get() = prefs.getInt("budgetCents", DEFAULT_BUDGET_CENTS)
        set(v) = prefs.edit().putInt("budgetCents", v).apply()

    var budgetAlertOn: Boolean
        get() = prefs.getBoolean("budgetAlertOn", true)
        set(v) = prefs.edit().putBoolean("budgetAlertOn", v).apply()

    /** Monat („2026-12“), für den die Warnung schon kam. */
    var budgetAlerted: String?
        get() = prefs.getString("budgetAlerted", null)
        set(v) = prefs.edit().putString("budgetAlerted", v).apply()

    /** Gemerkte Korrekturen von Bon-Namen („denner poulet“ → „Hühnerbrust“), Schlüssel [nameKey]. */
    var receiptNames: Map<String, String>
        get() = prefs.getString("receiptNames", null)?.let(::decodeNames).orEmpty()
        set(v) = prefs.edit().putString("receiptNames", encodeNames(v)).apply()

    /** Von Hand auf die Einkaufsliste gelegt (Nährwert-Vorschläge); fällt beim Abhaken weg. */
    var extraShopping: List<Ingredient>
        get() = prefs.getString("extraShopping", null)?.let(::decodePantry).orEmpty()
        set(v) = prefs.edit().putString("extraShopping", encodePantry(v)).apply()

    var dinner: DinnerChoice?
        get() {
            val id = prefs.getString("dinner", null) ?: return null
            val day = prefs.getString("dinnerDay", null)?.let(LocalDate::parse) ?: return null
            return DinnerChoice(id, day)
        }
        set(v) = prefs.edit().putString("dinner", v?.dishId).putString("dinnerDay", v?.day?.toString()).apply()

    fun shopping(day: LocalDate = LocalDate.now()): List<Ingredient> {
        val d = dishes
        return shoppingList(d, pantry, threshold, dinnerOn(dinner, d, day), extraShopping)
    }
}

fun loadNutritionTable(context: Context): List<Food> =
    parseNutritionTable(context.resources.openRawResource(R.raw.naehrwerte).bufferedReader().use { it.readText() })

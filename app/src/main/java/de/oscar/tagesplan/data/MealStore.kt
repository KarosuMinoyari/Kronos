package de.oscar.tagesplan.data

import de.oscar.tagesplan.logic.Facts
import de.oscar.tagesplan.logic.decodeFact
import de.oscar.tagesplan.logic.encodeFact
import de.oscar.tagesplan.logic.kcalOf
import android.content.Context
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmService
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.logic.CookedMeal
import de.oscar.tagesplan.logic.Dish
import de.oscar.tagesplan.logic.Ingredient
import de.oscar.tagesplan.logic.Meal
import de.oscar.tagesplan.logic.MealRecord
import de.oscar.tagesplan.logic.addToPantry
import de.oscar.tagesplan.logic.completeTodo
import de.oscar.tagesplan.logic.cook
import de.oscar.tagesplan.logic.decodePantry
import de.oscar.tagesplan.logic.deducted
import de.oscar.tagesplan.logic.encodePantry
import de.oscar.tagesplan.logic.mealCost
import de.oscar.tagesplan.logic.newlyLow
import de.oscar.tagesplan.logic.nextWakeTime
import de.oscar.tagesplan.logic.priceKey
import de.oscar.tagesplan.logic.todoQuest
import de.oscar.tagesplan.logic.unitPrice
import org.json.JSONArray
import org.json.JSONObject
import java.time.LocalDate
import java.time.LocalDateTime

/** Mahlzeiten-Protokoll und Zutatenpreise (SharedPreferences „meals“), dazu Abhaken und Rücknahme an einer Stelle. */
class MealStore(private val context: Context) {
    private val prefs = context.getSharedPreferences("meals", Context.MODE_PRIVATE)

    var records: List<MealRecord>
        get() = runCatching {
            val a = JSONArray(prefs.getString("records", "[]"))
            List(a.length()) { a.getJSONObject(it) }.map { o ->
                MealRecord(
                    LocalDate.parse(o.getString("day")),
                    Meal.valueOf(o.getString("meal")),
                    o.getBoolean("away"),
                    if (o.has("cents")) o.getInt("cents") else null,
                    o.optInt("unknown"),
                    if (o.has("dish")) o.getString("dish") else null,
                    decodePantry(o.optString("used")).orEmpty(),
                    if (o.has("kcal")) o.getInt("kcal") else null,
                    o.optString("facts").takeIf { it.isNotEmpty() }?.let(::decodeFact),
                )
            }
        }.getOrDefault(emptyList())
        private set(v) {
            val a = JSONArray()
            v.forEach { r ->
                a.put(
                    JSONObject().put("day", r.day.toString()).put("meal", r.meal.name).put("away", r.away).put("cents", r.cents)
                        .put("unknown", r.unknown).put("dish", r.dish).put("used", encodePantry(r.used)).put("kcal", r.kcal).put("facts", r.facts?.let(::encodeFact)),
                )
            }
            prefs.edit().putString("records", a.toString()).apply()
        }

    /** Cent je Grundeinheit, Schlüssel [priceKey]. */
    val prices: Map<String, Double>
        get() = runCatching {
            val o = JSONObject(prefs.getString("prices", "{}")!!)
            o.keys().asSequence().associateWith { o.getDouble(it) }
        }.getOrDefault(emptyMap())

    fun setPrice(item: Ingredient, cents: Int) {
        val all = prices + (priceKey(item.name, item.unit) to unitPrice(item, cents))
        val o = JSONObject()
        all.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("prices", o.toString()).apply()
    }

    private fun todo(meal: Meal) =
        TodoStore(context).load().firstOrNull { it.id == meal.todoId } ?: DefaultTodos.first { it.id == meal.todoId }

    fun done(meal: Meal, day: LocalDate) = todoQuest(todo(meal)).id in QuestStore(context).load().doneOn(day)

    /**
     * Mahlzeit abhaken. Auswärts: [cents] (null = ohne Preis). Selbst gekocht: [amounts] des Rezepts [dish] werden vom
     * Vorrat abgezogen und aus den Zutatenpreisen berechnet. Frühstück beendet den Morgenwecker für den Tag.
     */
    fun record(meal: Meal, away: Boolean, cents: Int?, dish: Dish? = null, amounts: List<Ingredient> = emptyList(), awayFacts: Facts? = null) {
        val today = LocalDate.now()
        if (done(meal, today)) return // z. B. Doppeltipp
        val quests = QuestStore(context)
        quests.save(completeTodo(quests.load(), todo(meal), today))
        var record = MealRecord(today, meal, away, cents, kcal = awayFacts?.kcal?.let { Math.round(it).toInt() }.takeIf { away }, facts = awayFacts.takeIf { away })
        if (!away && dish != null) {
            val kitchen = KitchenStore(context)
            val before = kitchen.pantry
            val after = cook(before, amounts)
            KitchenReminder.notifyLow(context, newlyLow(before, after))
            kitchen.pantry = after
            kitchen.addCooked(CookedMeal(today, dish.name, amounts))
            kitchen.lastCooked = dish.name to today
            val cost = mealCost(amounts, prices)
            record = record.copy(cents = cost.cents, unknown = cost.unknown.size, dish = dish.name, used = deducted(before, after), kcal = kcalOf(amounts, loadNutritionTable(context), kitchen.facts))
        }
        records = records.filterNot { it.day == today && it.meal == meal } + record
        if (meal == Meal.Breakfast) stopMorningAlarm()
    }

    /** Rücknahme: Haken weg, Vorrat und Nährwert-Eintrag zurück. */
    fun undo(meal: Meal) {
        val today = LocalDate.now()
        if (!done(meal, today)) return
        val quests = QuestStore(context)
        quests.save(completeTodo(quests.load(), todo(meal), today))
        records.firstOrNull { it.day == today && it.meal == meal }?.let { r ->
            val kitchen = KitchenStore(context)
            if (r.used.isNotEmpty()) kitchen.pantry = addToPantry(kitchen.pantry, r.used)
            r.dish?.let { name ->
                val cooked = kitchen.cookedMeals
                val i = cooked.indexOfLast { it.day == today && it.name == name }
                if (i >= 0) kitchen.cookedMeals = cooked.filterIndexed { k, _ -> k != i }
            }
            records = records - r
        }
        if (meal == Meal.Breakfast) Alarm.sync(context)
    }

    private fun stopMorningAlarm() {
        val alarm = AlarmStore(context)
        val now = LocalDateTime.now()
        // Vor der Weckzeit gefrühstückt: der Morgen zählt trotzdem als aufgestanden (Punkte wie beim Wecker).
        if (alarm.enabled) {
            nextWakeTime(PlanStore(context).load(), now)?.takeIf { it.toLocalDate() == now.toLocalDate() }?.let { alarm.morning = it }
        }
        if (alarm.morning?.toLocalDate() == now.toLocalDate()) Alarm.wakeUp(context)
        AlarmService.silence(context) // klingelt er gerade, ist er sofort still
        Alarm.sync(context)
    }
}

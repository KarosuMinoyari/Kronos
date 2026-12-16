package de.oscar.tagesplan.data

import de.oscar.tagesplan.logic.Facts
import de.oscar.tagesplan.logic.decodeFact
import de.oscar.tagesplan.logic.encodeFact
import de.oscar.tagesplan.logic.cookedKcal
import android.content.Context
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmService
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.alarm.BudgetAlert
import de.oscar.tagesplan.logic.CookedMeal
import de.oscar.tagesplan.logic.Snack
import de.oscar.tagesplan.logic.decodeSnacks
import de.oscar.tagesplan.logic.encodeSnacks
import de.oscar.tagesplan.logic.pruneSnacks
import de.oscar.tagesplan.logic.recook
import de.oscar.tagesplan.logic.removeCooked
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
import java.time.LocalTime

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
                    o.optString("time").takeIf { it.isNotEmpty() }?.let { runCatching { LocalTime.parse(it) }.getOrNull() },
                    o.optBoolean("edited"),
                    if (o.has("grams")) o.getInt("grams") else null,
                )
            }
        }.getOrDefault(emptyList())
        private set(v) {
            val a = JSONArray()
            v.forEach { r ->
                a.put(
                    JSONObject().put("day", r.day.toString()).put("meal", r.meal.name).put("away", r.away).put("cents", r.cents)
                        .put("unknown", r.unknown).put("dish", r.dish).put("used", encodePantry(r.used)).put("kcal", r.kcal).put("facts", r.facts?.let(::encodeFact)).put("time", r.time?.toString()).put("edited", r.edited).put("grams", r.grams),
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

    // ---- Snacks (seit 1.42.0): nur Kalorien und Preis, kein Vorrat-Abzug ----

    var snacks: List<Snack>
        get() = prefs.getString("snacks", null)?.let(::decodeSnacks).orEmpty()
        private set(v) = prefs.edit().putString("snacks", encodeSnacks(pruneSnacks(v, LocalDate.now()))).apply()

    fun addSnack(kcal: Int, cents: Int, day: LocalDate = LocalDate.now(), time: LocalTime? = nowMinute()) {
        snacks = snacks + Snack(System.currentTimeMillis(), day, kcal, cents, time)
        BudgetAlert.check(context)
    }

    /** Ändern (Markierung „bearbeitet“) oder, mit [new] null, löschen. */
    fun replaceSnack(old: Snack, new: Snack?) {
        snacks = snacks.mapNotNull { if (it.id == old.id) new?.copy(edited = true) else it }
        BudgetAlert.check(context)
    }

    // ---- Verlauf: Mahlzeiten nachträglich ändern, nachtragen, löschen ----

    /**
     * [old] durch [draft] ersetzen (null = Nachtrag). Selbst gekocht: die alte Menge geht zurück in den Vorrat, die neuen
     * [amounts] werden abgezogen (nie unter null), der Nährwert-Eintrag wird ersetzt. Haken und Punkte der Mahlzeit bleiben
     * unberührt, damit Tages-Rating und Streak nicht rückwirkend kippen.
     */
    fun saveRecord(old: MealRecord?, draft: MealRecord, amounts: List<Ingredient>?) {
        val kitchen = KitchenStore(context)
        val fresh = if (draft.away) null else amounts
        val redo = recook(kitchen.pantry, old?.takeIf { !it.away }?.used.orEmpty(), fresh)
        if (old != null || fresh != null) kitchen.pantry = redo.pantry
        var cooked = if (old != null && !old.away) removeCooked(kitchen.cookedMeals, old.day, old.dish) else kitchen.cookedMeals
        if (fresh != null) cooked = cooked + CookedMeal(draft.day, draft.dish ?: "Eigenes Gericht", fresh)
        kitchen.cookedMeals = cooked
        val record = draft.copy(used = redo.used.takeIf { fresh != null }.orEmpty(), edited = old != null)
        val list = records.toMutableList()
        val i = if (old == null) -1 else list.indexOf(old)
        if (i >= 0) list[i] = record else list.add(record)
        records = list
        BudgetAlert.check(context)
    }

    /** Online geschätzte Nährwerte an einen Eintrag hängen (ohne „bearbeitet“-Markierung). */
    fun setEstimate(old: MealRecord, facts: Facts) {
        records = records.map { if (it == old) it.copy(facts = facts, kcal = facts.kcal?.let { k -> Math.round(k).toInt() } ?: it.kcal) else it }
    }

    fun deleteRecord(old: MealRecord) {
        val kitchen = KitchenStore(context)
        if (!old.away) {
            kitchen.pantry = recook(kitchen.pantry, old.used, null).pantry
            kitchen.cookedMeals = removeCooked(kitchen.cookedMeals, old.day, old.dish)
        }
        records = records.toMutableList().also { it.remove(old) }
    }

    private fun todo(meal: Meal) =
        TodoStore(context).load().firstOrNull { it.id == meal.todoId } ?: DefaultTodos.first { it.id == meal.todoId }

    fun done(meal: Meal, day: LocalDate) = todoQuest(todo(meal)).id in QuestStore(context).load().doneOn(day)

    /**
     * Mahlzeit abhaken. Auswärts: [cents] (null = ohne Preis). Selbst gekocht: [amounts] des Rezepts [dish] werden vom
     * Vorrat abgezogen und aus den Zutatenpreisen berechnet. Frühstück beendet den Morgenwecker für den Tag.
     */
    fun record(meal: Meal, away: Boolean, cents: Int?, dish: Dish? = null, amounts: List<Ingredient> = emptyList(), awayFacts: Facts? = null, name: String? = null, grams: Int? = null) {
        val today = LocalDate.now()
        if (done(meal, today)) return // z. B. Doppeltipp
        val quests = QuestStore(context)
        quests.save(completeTodo(quests.load(), todo(meal), today))
        var record = MealRecord(today, meal, away, cents, time = nowMinute(), kcal = awayFacts?.kcal?.let { Math.round(it).toInt() }.takeIf { away }, facts = awayFacts.takeIf { away }, dish = name?.trim()?.takeIf { away && it.isNotEmpty() }, grams = grams.takeIf { away })
        if (!away && dish != null) {
            val kitchen = KitchenStore(context)
            val before = kitchen.pantry
            val after = cook(before, amounts)
            KitchenReminder.notifyLow(context, newlyLow(before, after))
            kitchen.pantry = after
            kitchen.addCooked(CookedMeal(today, dish.name, amounts))
            kitchen.lastCooked = dish.name to today
            val cost = mealCost(amounts, prices)
            record = record.copy(cents = cost.cents, unknown = cost.unknown.size, dish = dish.name, used = deducted(before, after), kcal = cookedKcal(amounts, loadNutritionTable(context), kitchen.facts))
        }
        records = records.filterNot { it.day == today && it.meal == meal } + record
        BudgetAlert.check(context)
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
            r.dish?.takeIf { !r.away }?.let { name ->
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
        if (alarm.wakeActive) {
            nextWakeTime(PlanStore(context).templates(), now)?.takeIf { it.toLocalDate() == now.toLocalDate() }?.let { alarm.morning = it }
        }
        if (alarm.morning?.toLocalDate() == now.toLocalDate()) Alarm.wakeUp(context)
        AlarmService.silence(context) // klingelt er gerade, ist er sofort still
        Alarm.sync(context)
    }
}

private fun nowMinute(): LocalTime = LocalTime.now().withSecond(0).withNano(0)

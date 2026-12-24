/*
 * Speichert Mahlzeiten und Snacks und bucht Vorrat und Punkte.
 */
package de.oscar.tagesplan.kueche.daten

import android.content.Context
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmService
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.alarm.BudgetAlert
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.global.daten.DefaultTodos
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.daten.QuestStore
import de.oscar.tagesplan.global.daten.TodoProof
import de.oscar.tagesplan.global.daten.TodoStore
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.TodoRules.completeTodo
import de.oscar.tagesplan.global.logik.TodoRules.todoQuest
import de.oscar.tagesplan.global.logik.WakeRules.nextWakeTime
import de.oscar.tagesplan.kueche.logik.CookedMeal
import de.oscar.tagesplan.kueche.logik.Dish
import de.oscar.tagesplan.kueche.logik.Facts
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.KitchenCodec.decodePantry
import de.oscar.tagesplan.kueche.logik.KitchenCodec.encodePantry
import de.oscar.tagesplan.kueche.logik.MealCosts.deducted
import de.oscar.tagesplan.kueche.logik.MealCosts.mealCost
import de.oscar.tagesplan.kueche.logik.MealCosts.priceKey
import de.oscar.tagesplan.kueche.logik.MealCosts.unitPrice
import de.oscar.tagesplan.kueche.logik.MealLog.recook
import de.oscar.tagesplan.kueche.logik.MealLog.removeCooked
import de.oscar.tagesplan.kueche.logik.MealRecord
import de.oscar.tagesplan.kueche.logik.NutritionLabel.decodeFact
import de.oscar.tagesplan.kueche.logik.NutritionLabel.encodeFact
import de.oscar.tagesplan.kueche.logik.NutritionRules.cookedKcal
import de.oscar.tagesplan.kueche.logik.OffResults.withEstimate
import de.oscar.tagesplan.kueche.logik.Pantry.addToPantry
import de.oscar.tagesplan.kueche.logik.Pantry.cook
import de.oscar.tagesplan.kueche.logik.Pantry.newlyLow
import de.oscar.tagesplan.kueche.logik.Snack
import de.oscar.tagesplan.kueche.logik.SnackBudget.decodeSnacks
import de.oscar.tagesplan.kueche.logik.SnackBudget.encodeSnacks
import de.oscar.tagesplan.kueche.logik.SnackBudget.pruneSnacks
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import org.json.JSONArray
import org.json.JSONObject

/**
 * Mahlzeiten-Protokoll und Zutatenpreise (SharedPreferences „meals“), dazu Abhaken und Rücknahme an einer Stelle.
 *
 * @property context Android-Context
 */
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
                    decodePantry(o.optString("eaten")).orEmpty(),
                )
            }
        }.getOrDefault(emptyList())
        private set(v) {
            val a = JSONArray()
            v.forEach { r ->
                a.put(
                    JSONObject().put("day", r.day.toString()).put("meal", r.meal.name).put("away", r.away).put("cents", r.cents)
                        .put("unknown", r.unknown).put("dish", r.dish).put("used", encodePantry(r.used)).put("kcal", r.kcal).put("facts", r.facts?.let(::encodeFact)).put("time", r.time?.toString()).put("edited", r.edited).put("grams", r.grams).put("eaten", encodePantry(r.eaten)),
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

    /**
     * Speichert den Preis einer Zutat.
     *
     * @param item Zutat
     * @param cents Betrag in Cent
     */
    fun setPrice(item: Ingredient, cents: Int) {
        val all = prices + (priceKey(item.name, item.unit) to unitPrice(item, cents))
        val o = JSONObject()
        all.forEach { (k, v) -> o.put(k, v) }
        prefs.edit().putString("prices", o.toString()).apply()
    }


    var snacks: List<Snack>
        get() = prefs.getString("snacks", null)?.let(::decodeSnacks).orEmpty()
        private set(v) = prefs.edit().putString("snacks", encodeSnacks(pruneSnacks(v, LocalDate.now()))).apply()

    /**
     * Trägt einen Snack ein und prüft das Budget.
     *
     * @param kcal Kalorien
     * @param cents Betrag in Cent
     * @param day betroffener Tag
     * @param time Uhrzeit
     */
    fun addSnack(kcal: Int, cents: Int, day: LocalDate = LocalDate.now(), time: LocalTime? = nowMinute()) {
        snacks = snacks + Snack(System.currentTimeMillis(), day, kcal, cents, time)
        BudgetAlert.check(context)
    }

    /**
     * Ändern (Markierung „bearbeitet“) oder, mit [new] null, löschen.
     *
     * @param old bisheriger Stand
     * @param new neuer Stand
     */
    fun replaceSnack(old: Snack, new: Snack?) {
        snacks = snacks.mapNotNull { if (it.id == old.id) new?.copy(edited = true) else it }
        BudgetAlert.check(context)
    }


    /**
     * Gegessene Mengen eines gekochten Eintrags; ältere haben nur den Nährwert-Eintrag bzw. das Abgebuchte.
     *
     * @param r eingetragene Mahlzeit
     * @return Zutaten mit Mengen
     */
    fun eatenOf(r: MealRecord): List<Ingredient> = r.eaten.ifEmpty {
        KitchenStore(context).cookedMeals.firstOrNull { it.day == r.day && it.name == cookedName(r) }?.used ?: r.used
    }

    /**
     * Name eines gekochten Eintrags.
     *
     * @param r eingetragene Mahlzeit
     * @return Rezeptname oder „Eigenes Gericht“
     */
    private fun cookedName(r: MealRecord) = r.dish ?: "Eigenes Gericht"

    /**
     * Einträge mit eigenen Nährwerten haben keinen Nährwert-Eintrag (siehe weekShares).
     *
     * @param cooked gekochte Mahlzeiten
     * @param r eingetragene Mahlzeit
     * @return Protokoll ohne den zugehörigen Eintrag
     */
    private fun cookedWithout(cooked: List<CookedMeal>, r: MealRecord) =
        if (r.away || r.facts != null) cooked else removeCooked(cooked, r.day, cookedName(r))

    /**
     * [old] durch [draft] ersetzen (null = Nachtrag). Selbst gekocht: gebucht wird nur der Unterschied zum alten Stand
     * (alte Menge zurück, [amounts] abziehen, nie unter null); bei gleichen Mengen bleibt der Vorrat unberührt.
     * Haken und Punkte bleiben, damit Tages-Rating und Streak nicht rückwirkend kippen.
     *
     * @param old bisheriger Stand
     * @param draft neuer Stand des Eintrags
     * @param amounts Mengen der Zutaten
     */
    fun saveRecord(old: MealRecord?, draft: MealRecord, amounts: List<Ingredient>?) {
        val kitchen = KitchenStore(context)
        val fresh = if (draft.away) null else amounts
        val oldUsed = old?.takeIf { !it.away }?.used.orEmpty()
        val same = old != null && !old.away && fresh != null && fresh == eatenOf(old)
        var cooked = if (old != null) cookedWithout(kitchen.cookedMeals, old) else kitchen.cookedMeals
        var used = oldUsed
        if (!same) {
            val redo = recook(kitchen.pantry, oldUsed, fresh)
            if (redo.pantry != kitchen.pantry) {
                KitchenReminder.notifyLow(context, newlyLow(kitchen.pantry, redo.pantry))
                kitchen.pantry = redo.pantry
            }
            used = redo.used
        }
        val record = draft.copy(used = used.takeIf { fresh != null }.orEmpty(), eaten = fresh.orEmpty(), edited = old != null)
        if (fresh != null && record.facts == null) cooked = cooked + CookedMeal(record.day, cookedName(record), fresh)
        kitchen.cookedMeals = cooked
        val list = records.toMutableList()
        val i = if (old == null) -1 else list.indexOf(old)
        if (i >= 0) list[i] = record else list.add(record)
        records = list
        unskip(record.day, record.meal)
        BudgetAlert.check(context)
    }


    /**
     * Schlüssel für „nicht gegessen“.
     *
     * @param day betroffener Tag
     * @param meal Mahlzeit
     * @return Text aus Datum und Mahlzeit
     */
    private fun skipKey(day: LocalDate, meal: Meal) = "$day|${meal.name}"

    /**
     * Ob die Mahlzeit als nicht gegessen markiert ist.
     *
     * @param day betroffener Tag
     * @param meal Mahlzeit
     * @return true, wenn ausgelassen
     */
    fun skipped(day: LocalDate, meal: Meal) = skipKey(day, meal) in prefs.getStringSet("skipped", null).orEmpty()

    /**
     * Entfernt die Markierung „nicht gegessen“.
     *
     * @param day betroffener Tag
     * @param meal Mahlzeit
     */
    private fun unskip(day: LocalDate, meal: Meal) =
        prefs.edit().putStringSet("skipped", prefs.getStringSet("skipped", null).orEmpty() - skipKey(day, meal)).apply()

    /**
     * Mahlzeit nicht gegessen: alle Einträge dieses Tages dazu weg, Zutaten zurück; heute auch der Haken.
     *
     * @param day betroffener Tag
     * @param meal Mahlzeit
     */
    fun skip(day: LocalDate, meal: Meal) {
        records.filter { it.day == day && it.meal == meal }.forEach(::deleteRecord)
        prefs.edit().putStringSet("skipped", prefs.getStringSet("skipped", null).orEmpty() + skipKey(day, meal)).apply()
        if (day == LocalDate.now() && done(meal, day)) {
            val quests = QuestStore(context)
            quests.save(completeTodo(quests.load(), todo(meal), day))
            if (meal == Meal.Breakfast) Alarm.sync(context)
        }
    }

    /**
     * Online geschätzte Nährwerte an einen Eintrag hängen (ohne „bearbeitet“-Markierung).
     *
     * @param old bisheriger Stand
     * @param facts Nährwerte
     */
    fun setEstimate(old: MealRecord, facts: Facts) {
        records = records.map { if (it == old) withEstimate(it, facts) else it }
    }

    /**
     * Löscht einen Eintrag und bucht den Vorrat zurück.
     *
     * @param old bisheriger Stand
     */
    fun deleteRecord(old: MealRecord) {
        val kitchen = KitchenStore(context)
        if (!old.away) {
            kitchen.pantry = recook(kitchen.pantry, old.used, null).pantry
            kitchen.cookedMeals = cookedWithout(kitchen.cookedMeals, old)
        }
        records = records.toMutableList().also { it.remove(old) }
    }

    /**
     * Der To-do-Eintrag zu einer Mahlzeit.
     *
     * @param meal Mahlzeit
     * @return Eintrag
     */
    private fun todo(meal: Meal) =
        TodoStore(context).load().firstOrNull { it.id == meal.todoId } ?: DefaultTodos.first { it.id == meal.todoId }

    /**
     * Ob die Mahlzeit abgehakt ist.
     *
     * @param meal Mahlzeit
     * @param day betroffener Tag
     * @return true, wenn abgehakt
     */
    fun done(meal: Meal, day: LocalDate) = todoQuest(todo(meal)).id in QuestStore(context).load().doneOn(day)

    /**
     * Mahlzeit abhaken. Auswärts: [cents] (null = ohne Preis). Selbst gekocht: [amounts] des Rezepts [dish] werden vom
     * Vorrat abgezogen und aus den Zutatenpreisen berechnet. Frühstück beendet den Morgenwecker für den Tag.
     *
     * @param meal Mahlzeit
     * @param away true = auswärts gegessen
     * @param cents Betrag in Cent
     * @param dish Rezept
     * @param amounts Mengen der Zutaten
     * @param awayFacts Nährwerte eines Auswärts-Essens
     * @param name Name, null = keiner
     * @param grams Menge in Gramm
     */
    fun record(meal: Meal, away: Boolean, cents: Int?, dish: Dish? = null, amounts: List<Ingredient> = emptyList(), awayFacts: Facts? = null, name: String? = null, grams: Int? = null) {
        val today = LocalDate.now()
        if (done(meal, today)) return // z. B. Doppeltipp
        val quests = QuestStore(context)
        quests.save(completeTodo(quests.load(), todo(meal), today))
        records.filter { it.day == today && it.meal == meal }.forEach(::deleteRecord)
        unskip(today, meal)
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
            record = record.copy(cents = cost.cents, unknown = cost.unknown.size, dish = dish.name, used = deducted(before, after), eaten = amounts, kcal = cookedKcal(amounts, loadNutritionTable(context), kitchen.facts))
        }
        records = records + record
        BudgetAlert.check(context)
        if (meal == Meal.Breakfast) stopMorningAlarm()
    }

    /**
     * Mahlzeit per Foto abhaken: Haken und Punkte wie beim Eintragen, aber ohne Eintrag im Verlauf (kein Preis, keine
     * Nährwerte, kein Abzug vom Vorrat). Das Foto selbst wird nicht gespeichert und nicht geprüft. Frühstück beendet
     * den Morgenwecker für den Tag.
     *
     * @param meal Mahlzeit
     */
    fun recordPhoto(meal: Meal) {
        val today = LocalDate.now()
        if (done(meal, today)) return // z. B. Doppeltipp
        val quests = QuestStore(context)
        quests.save(completeTodo(quests.load(), todo(meal), today, TodoProof.Photo))
        unskip(today, meal)
        if (meal == Meal.Breakfast) stopMorningAlarm()
    }

    /**
     * Rücknahme: Haken weg, Vorrat und Nährwert-Eintrag zurück.
     *
     * @param meal Mahlzeit
     */
    fun undo(meal: Meal) {
        val today = LocalDate.now()
        if (!done(meal, today)) return
        val quests = QuestStore(context)
        quests.save(completeTodo(quests.load(), todo(meal), today))
        records.firstOrNull { it.day == today && it.meal == meal }?.let { r ->
            val kitchen = KitchenStore(context)
            if (r.used.isNotEmpty()) kitchen.pantry = addToPantry(kitchen.pantry, r.used)
            kitchen.cookedMeals = cookedWithout(kitchen.cookedMeals, r)
            records = records - r
        }
        if (meal == Meal.Breakfast) Alarm.sync(context)
    }

    /** Stellt den Morgenwecker ab, wenn das Frühstück abgehakt wurde. */
    private fun stopMorningAlarm() {
        val alarm = AlarmStore(context)
        val now = LocalDateTime.now()
        // Vor der Weckzeit gefrühstückt: der Morgen zählt trotzdem als aufgestanden (Punkte wie beim Wecker).
        if (alarm.wakeActive) {
            nextWakeTime(PlanStore(context).templates(), now, alarm.wakeOffset, alarm.wakeOverride)?.takeIf { it.toLocalDate() == now.toLocalDate() }?.let { alarm.morning = it }
        }
        if (alarm.morning?.toLocalDate() == now.toLocalDate()) Alarm.wakeUp(context)
        AlarmService.silence(context) // klingelt er gerade, ist er sofort still
        Alarm.sync(context)
    }
}

/**
 * Aktuelle Uhrzeit ohne Sekunden.
 *
 * @return Uhrzeit
 */
private fun nowMinute(): LocalTime = LocalTime.now().withSecond(0).withNano(0)

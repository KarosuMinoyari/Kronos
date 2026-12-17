/*
 * Speichert den bearbeiteten Tagesplan und den Wochenplan.
 */
package de.oscar.tagesplan.global.daten

import de.oscar.tagesplan.global.logik.WeekRules.templateOn
import de.oscar.tagesplan.global.logik.DayPlans
import de.oscar.tagesplan.global.logik.WeekPlanMerge.removeDateJson
import de.oscar.tagesplan.global.logik.WeekPlanMerge.removeAllDatesJson
import de.oscar.tagesplan.global.logik.WeekPlanMerge.mergeWeekJson
import android.content.Context
import de.oscar.tagesplan.global.logik.PlanCodec.decodePlan
import de.oscar.tagesplan.global.logik.PlanCodec.encodePlan
import de.oscar.tagesplan.global.logik.WakeRules.isAutoScored
import de.oscar.tagesplan.global.logik.WeekImport
import de.oscar.tagesplan.global.logik.WeekPlan
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import de.oscar.tagesplan.global.logik.WeekRules.planFor
import java.time.LocalDate
import org.json.JSONObject

/**
 * Speichert den bearbeiteten Tagesplan lokal; ohne Eintrag gilt [DefaultPlan].
 *
 * @param context Android-Context
 */
class PlanStore(context: Context) {
    private val prefs = context.getSharedPreferences("plan", Context.MODE_PRIVATE)

    /**
     * Lädt den Plan.
     *
     * @return gespeicherter Plan, sonst der Standardplan
     */
    fun load(): List<PlanBlock> {
        val plan = prefs.getString("blocks", null)?.let(::decodePlan) ?: return DefaultPlan
        // Einmalig (1.11.0): Aufstehen und Schlafen bekommen ihre Standard-Punkte, falls dort noch 0 steht.
        if (prefs.getBoolean("autoPoints", false)) return plan
        val migrated = plan.map { if (it.points == 0 && isAutoScored(it)) it.copy(points = defaultPointsFor(it.title)) else it }
        prefs.edit().putBoolean("autoPoints", true).apply()
        if (migrated != plan) save(migrated)
        return migrated
    }

    /**
     * Speichert den Plan, nach Startzeit sortiert.
     *
     * @param plan Blöcke des Tagesplans
     */
    fun save(plan: List<PlanBlock>) {
        prefs.edit().putString("blocks", encodePlan(plan.sortedBy { it.start })).apply()
    }

    /** Verwirft den eigenen Plan. */
    fun reset() {
        prefs.edit().remove("blocks").apply()
    }

    /**
     * Importierter Wochenplan oder null. Gespeichert wird die geprüfte Datei als Text.
     *
     * @return Wochenplan oder null
     */
    fun week(): WeekPlan? = prefs.getString("week", null)?.let { (parseWeekPlan(it) as? WeekImport.Ok)?.week }

    /**
     * Prüft [json] und führt es mit dem Gespeicherten zusammen ([mergeWeekJson]: „wochenplan“ ersetzt die Wochentage,
     * „daten“ kommen dazu). Bei Fehler bleibt alles, wie es war.
     *
     * @param json Inhalt der Datei
     * @param today heutiges Datum (alte Einträge fallen weg)
     * @return neuer Wochenplan oder Fehlertext
     */
    fun importWeek(json: String, today: LocalDate = LocalDate.now()): WeekImport {
        val alone = parseWeekPlan(json) as? WeekImport.Ok ?: return parseWeekPlan(json)
        val merged = runCatching { mergeWeekJson(prefs.getString("week", null), json, today) }.getOrNull()
            ?: return WeekImport.Error("Die Datei ließ sich nicht mit dem bisherigen Wochenplan zusammenführen.")
        return when (val r = parseWeekPlan(merged)) {
            is WeekImport.Ok -> {
                prefs.edit().putString("week", merged).apply()
                WeekImport.Ok(r.week, hasWeek = alone.hasWeek, newDates = alone.newDates)
            }
            is WeekImport.Error -> WeekImport.Error("Zusammen mit dem bisherigen Wochenplan: ${r.message}")
        }
    }

    /** Entfernt den Wochenplan. */
    fun clearWeek() {
        prefs.edit().remove("week").apply()
    }

    /**
     * Entfernt einen Eintrag unter „daten“.
     *
     * @param key Schlüssel wie in der Datei
     */
    fun removeDate(key: String) = rewrite { removeDateJson(it, key) }

    /** Entfernt alle Einträge unter „daten“, die Wochentage bleiben. */
    fun removeAllDates() = rewrite(::removeAllDatesJson)

    /**
     * Ändert den gespeicherten Text; scheitert die Änderung, bleibt er.
     *
     * @param change liefert den neuen Text, null = Wochenplan löschen
     */
    private fun rewrite(change: (String) -> String?) {
        val stored = prefs.getString("week", null) ?: return
        val next = runCatching { change(stored) }.getOrElse { return }
        prefs.edit().apply { if (next == null) remove("week") else putString("week", next) }.apply()
    }

    /**
     * Plan für [date]: Vorlage des Wochentags (sonst Tagesplan, Abend nach der Wahl des Tages) plus Termine aus dem Wochenplan.
     *
     * @param date Datum
     * @return Blöcke des Tages
     */
    fun forDay(date: LocalDate = LocalDate.now()): List<PlanBlock> = week().planFor(load(), date, eveningChoice(date))

    /**
     * Plan je Datum mit Terminen, wie Heute ihn zeigt (Schlafzeit, Nacht-Rating). Liest Plan und Wochenplan nur einmal.
     *
     * @return Funktion Datum → Blöcke
     */
    fun days(): DayPlans {
        val base = load()
        val week = week()
        val choices = eveningChoices()
        return { date -> week.planFor(base, date, choices.optString(date.toString()).ifEmpty { null }) }
    }

    /**
     * Vorlage je Datum ohne Termine (Weckzeit, Aufsteh-Punkte), wie bei den Block-Weckern.
     *
     * @return Funktion Datum → Blöcke
     */
    fun templates(): DayPlans {
        val base = load()
        val week = week()
        val choices = eveningChoices()
        return { date -> week.templateOn(base, date, choices.optString(date.toString()).ifEmpty { null }) }
    }

    /**
     * Abend-Wahl je Datum (nur dieser Tag; 35 Tage aufbewahrt, damit das Rating vergangene Tage richtig bewertet).
     *
     * @param date Datum
     * @return Name der Variante oder null
     */
    fun eveningChoice(date: LocalDate): String? = eveningChoices().optString(date.toString()).ifEmpty { null }

    /**
     * Speichert die Abend-Wahl und verwirft alte Einträge.
     *
     * @param date Datum
     * @param name Name
     */
    fun chooseEvening(date: LocalDate, name: String) {
        val all = eveningChoices().put(date.toString(), name)
        all.keys().asSequence().toList().filter { runCatching { LocalDate.parse(it) }.getOrNull()?.isBefore(date.minusDays(35)) != false }.forEach(all::remove)
        prefs.edit().putString("evening", all.toString()).apply()
    }

    /**
     * Liest alle gespeicherten Abend-Wahlen.
     *
     * @return JSON-Objekt Datum → Variante
     */
    private fun eveningChoices() = runCatching { JSONObject(prefs.getString("evening", null) ?: "{}") }.getOrElse { JSONObject() }

    /** Frage „Wo isst du heute?“ vor der Abend-Wahl, Standard an. */
    var eveningAsk: Boolean
        get() = prefs.getBoolean("eveningAsk", true)
        set(v) = prefs.edit().putBoolean("eveningAsk", v).apply()
}

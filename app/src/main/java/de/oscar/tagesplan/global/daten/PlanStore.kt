/*
 * Speichert den bearbeiteten Tagesplan und den Wochenplan.
 */
package de.oscar.tagesplan.global.daten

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
     * Prüft und speichert [json]; bei Fehler bleibt der bisherige Wochenplan.
     *
     * @param json JSON-Text
     * @return Ergebnis der Prüfung
     */
    fun importWeek(json: String): WeekImport = parseWeekPlan(json).also {
        if (it is WeekImport.Ok) prefs.edit().putString("week", json).apply()
    }

    /** Entfernt den Wochenplan. */
    fun clearWeek() {
        prefs.edit().remove("week").apply()
    }

    /**
     * Plan für [date]: Vorlage des Wochentags (sonst Tagesplan, Abend nach der Wahl des Tages) plus Termine aus dem Wochenplan.
     *
     * @param date Datum
     * @return Blöcke des Tages
     */
    fun forDay(date: LocalDate = LocalDate.now()): List<PlanBlock> = week().planFor(load(), date.dayOfWeek, eveningChoice(date))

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

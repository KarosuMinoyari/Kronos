/*
 * Führt eine neu geladene Wochenplan-Datei mit dem gespeicherten Text zusammen und entfernt einzelne Daten.
 * Arbeitet auf dem JSON-Text, den global/daten/PlanStore speichert; die Prüfung macht WeekPlanParser.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.WeekPlanParser.WEEK_FORMAT_VERSION
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseDateKey
import java.time.LocalDate
import org.json.JSONObject

/** Zusammenführen und Aufräumen des gespeicherten Wochenplan-Texts. */
object WeekPlanMerge {
    /** Vergangene Einträge unter „daten“ bleiben so lange (Rating rückwirkend bis 30 Tage), dann fallen sie beim nächsten Laden weg. */
    const val KEEP_PAST_DATES_DAYS = 40

    /**
     * „wochenplan“ in der neuen Datei ersetzt Wochentage und „zeitraum“; ohne bleiben die bisherigen (ein „zeitraum“
     * allein ersetzt nur ihn). „daten“ kommen dazu; bisherige Einträge mit demselben Zeitraum oder einer unerlaubten
     * Überschneidung fallen weg, ebenso Einträge, die vor mehr als [KEEP_PAST_DATES_DAYS] Tagen endeten.
     *
     * @param stored bisher gespeicherter Text oder null
     * @param incoming neue Datei (schon geprüft)
     * @param today heutiges Datum
     * @return zu speichernder Text
     */
    fun mergeWeekJson(stored: String?, incoming: String, today: LocalDate): String {
        val inc = JSONObject(incoming.trim().removePrefix("\uFEFF"))
        val old = stored?.let { runCatching { JSONObject(it) }.getOrNull() }
        val out = JSONObject()
        val weekSource = if (inc.has("wochenplan") || old == null) inc else old
        weekSource.opt("wochenplan")?.takeIf { it != JSONObject.NULL }?.let { out.put("wochenplan", it) }
        (if (inc.has("zeitraum") || inc.has("wochenplan")) inc else old)?.opt("zeitraum")?.takeIf { it != JSONObject.NULL }?.let { out.put("zeitraum", it) }
        val limit = today.minusDays(KEEP_PAST_DATES_DAYS.toLong())
        val newDates = inc.optJSONObject("daten") ?: JSONObject()
        val newRanges = newDates.keys().asSequence().map { k -> parseDateKey(k).let { (f, t) -> DateEntry(k, f, t) } }.toList()
        val dates = JSONObject()
        old?.optJSONObject("daten")?.let { od ->
            od.keys().forEach { key ->
                val (f, t) = runCatching { parseDateKey(key) }.getOrNull() ?: return@forEach
                val e = DateEntry(key, f, t)
                // Verschachtelte Zeiträume dürfen bleiben (der kürzere gilt), alles andere Überlappende ersetzt die neue Datei.
                val replaced = newRanges.any { n -> n.overlaps(e) && !n.nestedIn(e) && !e.nestedIn(n) }
                if (!t.isBefore(limit) && !replaced) dates.put(key, od.get(key))
            }
        }
        newRanges.filter { !it.to.isBefore(limit) }.forEach { dates.put(it.key, newDates.get(it.key)) }
        if (dates.length() > 0) out.put("daten", dates)
        val weekVersion = (weekSource.opt("version") as? Int) ?: WEEK_FORMAT_VERSION
        // „daten“ und „zeitraum“ gibt es erst ab Version 3; reine Wochentage behalten ihre Version (andere Typ-Regeln in Version 1).
        out.put("version", if (out.has("daten") || out.has("zeitraum") || !out.has("wochenplan")) WEEK_FORMAT_VERSION else weekVersion)
        return out.toString()
    }

    /**
     * Entfernt einen Eintrag unter „daten“.
     *
     * @param stored gespeicherter Text
     * @param key Schlüssel wie in der Datei
     * @return neuer Text, null = nichts mehr übrig
     */
    fun removeDateJson(stored: String, key: String): String? {
        val o = JSONObject(stored)
        o.optJSONObject("daten")?.let { it.remove(key); if (it.length() == 0) o.remove("daten") }
        return o.takeIf { it.has("wochenplan") || it.has("daten") }?.toString()
    }

    /**
     * Entfernt alle Einträge unter „daten“, die Wochentage bleiben.
     *
     * @param stored gespeicherter Text
     * @return neuer Text, null = nichts mehr übrig
     */
    fun removeAllDatesJson(stored: String): String? {
        val o = JSONObject(stored)
        o.remove("daten")
        return o.takeIf { it.has("wochenplan") }?.toString()
    }
}

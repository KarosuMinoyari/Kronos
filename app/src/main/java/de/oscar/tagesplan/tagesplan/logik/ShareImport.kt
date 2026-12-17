/*
 * Erkennt und übernimmt geteilte Importe.
 */
/*
 * Import über das Teilen-Menü (und „Öffnen mit“): am Inhalt erkennen, welches Format gemeint ist, dann den
 * vorhandenen Import des Formats nutzen. Kein Netz: nur lokale Inhalte (content://) oder geteilter Text.
 */
package de.oscar.tagesplan.tagesplan.logik

import de.oscar.tagesplan.global.logik.TaskMerge
import de.oscar.tagesplan.global.logik.TaskImportRules.taskSummary
import de.oscar.tagesplan.global.logik.TaskImportRules.parseTaskImport
import de.oscar.tagesplan.global.logik.TaskImport
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.WeekImport
import de.oscar.tagesplan.global.logik.WeekPlan
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseWeekPlan
import org.json.JSONObject

/** Bekannte JSON-Formate. Neues Format: hier eintragen und in [detectImport] am Inhalt erkennen. */
enum class ImportKind { WeekPlan, Unknown }

/**
 * Meldung für die Oberfläche nach einem Import.
 *
 * @property text Text
 * @property error true = Fehlermeldung
 */
data class ImportNotice(val text: String, val error: Boolean)

/** Erkennt und übernimmt geteilte Importe. */
object ShareImport {
    /** Größere Dateien werden abgelehnt (gilt auch für „Wochenplan laden“ in den Optionen). */
    const val MAX_IMPORT_BYTES = 1024 * 1024

    /**
     * Nur lokale Inhalte sind erlaubt; Web-Adressen (http/https) und alles andere werden nie geöffnet.
     *
     * @param scheme Schema der Adresse
     * @return true nur für content://
     */
    fun importSchemeAllowed(scheme: String?): Boolean = scheme == "content"

    /**
     * JSON-Objekt aus geteiltem Text: eine KI-Antwort bringt oft ```json-Zäune und Sätze davor oder danach mit.
     * Ist der Text selbst kein Objekt, gilt der Teil von der ersten „{“ bis zur letzten „}“.
     *
     * @param text Text
     * @return JSON-Text
     */
    fun extractJson(text: String): String {
        val t = text.trim().removePrefix("﻿").trim()
        if (t.startsWith("{")) return t
        val from = t.indexOf('{')
        val to = t.lastIndexOf('}')
        return if (from >= 0 && to > from) t.substring(from, to + 1) else t
    }

    /**
     * Format am Inhalt erkennen: ein JSON-Objekt mit Feld „wochenplan“, „daten“ oder „aufgaben“ ist eine
     * Wochenplan-Datei.
     *
     * @param text Text
     * @return erkanntes Format
     */
    fun detectImport(text: String): ImportKind {
        val root = runCatching { JSONObject(extractJson(text)) }.getOrNull() ?: return ImportKind.Unknown
        return if (root.has("wochenplan") || root.has("daten") || root.has("aufgaben")) ImportKind.WeekPlan else ImportKind.Unknown
    }

    /**
     * Geteilten Inhalt übernehmen. [bytes] null = nicht lesbar. [hadWeek]: es gab schon einen Wochenplan (wird ersetzt).
     * [importWeek] ist der vorhandene Wochenplan-Import (prüft und speichert nur bei Erfolg), [importTasks] übernimmt
     * die Aufgaben aus „aufgaben“. Fehler ändern nichts.
     *
     * @param bytes Rohdaten
     * @param hadWeek true = es gab schon einen Wochenplan
     * @param importWeek prüft und speichert den Wochenplan
     * @param importTasks speichert geprüfte Aufgaben
     * @return Meldung
     */
    fun importShared(
        bytes: ByteArray?,
        hadWeek: Boolean,
        importWeek: (String) -> WeekImport,
        importTasks: (List<TodoItem>) -> TaskMerge = { TaskMerge(0, it.size) },
    ): ImportNotice {
        if (bytes == null) return ImportNotice("Die geteilte Datei ließ sich nicht öffnen.", error = true)
        if (bytes.size > MAX_IMPORT_BYTES) return ImportNotice("Die Datei ist zu groß (über 1 MB). Nichts geändert.", error = true)
        return importText(bytes.toString(Charsets.UTF_8), hadWeek, importWeek, importTasks)
    }

    /**
     * Text einer Wochenplan-Datei übernehmen (Teilen-Menü und Optionen). Erst werden die Aufgaben geprüft, dann der
     * Wochenplan-Teil geladen, zuletzt die Aufgaben gespeichert: ein Fehler irgendwo ändert nichts.
     *
     * @param raw Inhalt
     * @param hadWeek true = es gab schon einen Wochenplan
     * @param importWeek prüft und speichert den Wochenplan
     * @param importTasks speichert geprüfte Aufgaben
     * @param weekSummary formuliert die Meldung zum Wochenplan-Teil
     * @return Meldung
     */
    fun importText(
        raw: String,
        hadWeek: Boolean,
        importWeek: (String) -> WeekImport,
        importTasks: (List<TodoItem>) -> TaskMerge,
        weekSummary: (WeekImport.Ok, Boolean) -> String = ::importSummary,
    ): ImportNotice {
        val text = extractJson(raw)
        if (detectImport(text) == ImportKind.Unknown) {
            // Kein JSON: die bekannte Meldung des Wochenplan-Imports; gültiges JSON in fremdem Format: unbekannt.
            val parsed = parseWeekPlan(text)
            val reason = if (parsed is WeekImport.Error && runCatching { JSONObject(text) }.isFailure) parsed.message
            else "Unbekanntes Format. Kronos kann Wochenpläne (Feld „wochenplan“, „daten“ oder „aufgaben“) übernehmen."
            return ImportNotice("Nicht übernommen: $reason Nichts geändert.", error = true)
        }
        val tasks = when (val t = parseTaskImport(text)) {
            is TaskImport.Error -> return ImportNotice("Nicht übernommen: ${t.message} Nichts geändert.", error = true)
            is TaskImport.Ok -> t.items
            null -> null
        }
        val root = JSONObject(text)
        // Eine Datei nur mit „aufgaben“ lässt den Wochenplan unberührt.
        val weekText = if (root.has("wochenplan") || root.has("daten")) {
            when (val r = importWeek(text)) {
                is WeekImport.Ok -> weekSummary(r, hadWeek)
                is WeekImport.Error -> return ImportNotice("Nicht übernommen: ${r.message} Der bisherige Plan bleibt.", error = true)
            }
        } else null
        val taskText = tasks?.let { taskSummary(importTasks(it)) }
        return ImportNotice(listOfNotNull(weekText, taskText).joinToString(" "), error = false)
    }

    /**
     * Meldung in Optionen → Wochenplan nach „Wochenplan laden“ (mit Zahl der Termine und Vorlagen).
     *
     * @param r Ergebnis des Imports
     * @param hadWeek true, wenn vorher schon ein Wochenplan da war
     * @return Text
     */
    fun weekLoadSummary(r: WeekImport.Ok, hadWeek: Boolean): String =
        if (!r.hasWeek) importSummary(r, hadWeek = true)
        else "Wochenplan geladen: ${r.week.days.values.sumOf { it.entries.size }} Termine, " +
            "${r.week.days.values.count { it.template != null }} Tage mit eigener Vorlage" +
            (if (r.newDates > 0) ", ${r.newDates} ${if (r.newDates == 1) "Datum" else "Daten"}." else ".")

    /**
     * Meldung nach einem Import: Wochentage (ersetzt) und/oder einzelne Daten (ergänzt).
     *
     * @param r Ergebnis des Imports
     * @param hadWeek true, wenn vorher schon ein Wochenplan da war
     * @return Meldungstext
     */
    fun importSummary(r: WeekImport.Ok, hadWeek: Boolean): String {
        val dates = r.newDates.takeIf { it > 0 }?.let { "$it ${if (it == 1) "Datum" else "Daten"}" }
        if (!r.hasWeek) return "${dates ?: "Keine Daten"} übernommen. Wochentage unverändert."
        val days = r.week.days.values.count { it.entries.isNotEmpty() || it.template != null }
        return "Wochenplan übernommen: $days ${if (days == 1) "Tag" else "Tage"}" + (dates?.let { ", $it" } ?: "") +
            if (hadWeek) " (bisherige Wochentage ersetzt)." else "."
    }
}

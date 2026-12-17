/*
 * Eigene Aufgaben aus der Wochenplan-Datei (Feld „aufgaben“, nur Version 3): dieselben Aufgaben wie im Editor
 * (einmal, täglich, an Wochentagen, länger), dazu für täglich und Wochentage ein Gültigkeitszeitraum und
 * Ausnahmetage. Gerufen vom Import (tagesplan/logik/ShareImport.kt), gespeichert über TodoStore.merge.
 * Format: docs/wochenplan-format.md, Abschnitt „Aufgaben“.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import de.oscar.tagesplan.global.logik.WeekPlanParser.parseDate
import org.json.JSONArray
import org.json.JSONObject
import java.text.Normalizer
import java.time.DayOfWeek
import java.time.LocalDate

/** Ergebnis von [TaskImportRules.parseTaskImport]. */
sealed interface TaskImport {
    /**
     * Geprüfte Aufgaben.
     *
     * @property items Aufgaben
     */
    data class Ok(val items: List<TodoItem>) : TaskImport

    /**
     * Die Datei ist ungültig.
     *
     * @property message verständlicher Fehlertext
     */
    data class Error(val message: String) : TaskImport
}

/** Aufgaben aus einer Datei haben IDs mit diesem Anfang; nochmal laden ersetzt die mit derselben ID. */
const val IMPORTED_TASK_PREFIX = "imp-"

/** So viele Aufgaben höchstens in einer Datei. */
const val MAX_IMPORT_TASKS = 200

/**
 * Ergebnis beim Zusammenführen.
 *
 * @property added neu angelegte Aufgaben
 * @property updated ersetzte (gleiche ID)
 */
data class TaskMerge(val added: Int, val updated: Int)

/** Liest, prüft und führt Aufgaben aus Dateien zusammen. */
object TaskImportRules {
    /** Abbruch mit verständlichem Text. */
    private class BadTask(message: String) : Exception(message)

    /** Erlaubte Felder einer Aufgabe; alles andere ist meist ein Tippfehler und wird abgelehnt. */
    private val fields = setOf("id", "titel", "stufe", "uhrzeit", "wann", "datum", "tage", "von", "bis", "ausser", "dauer", "woche", "anzahl", "wiederholen")

    /** Kurznamen der Wochentage in der Datei. */
    private val weekdays = linkedMapOf(
        "mo" to DayOfWeek.MONDAY, "di" to DayOfWeek.TUESDAY, "mi" to DayOfWeek.WEDNESDAY, "do" to DayOfWeek.THURSDAY,
        "fr" to DayOfWeek.FRIDAY, "sa" to DayOfWeek.SATURDAY, "so" to DayOfWeek.SUNDAY,
    )

    /**
     * Liest das Feld „aufgaben“ aus der ganzen Datei. Wirft nie.
     *
     * @param text Inhalt der Datei
     * @return Aufgaben oder Fehler; null = die Datei hat keine Aufgaben
     */
    fun parseTaskImport(text: String): TaskImport? {
        val root = runCatching { JSONObject(text.trim().removePrefix("﻿")) }.getOrNull() ?: return null
        if (!root.has("aufgaben")) return null
        return try {
            if (root.opt("version") != 3) throw BadTask("„aufgaben“ gibt es erst ab Version 3. Bitte \"version\": 3 eintragen.")
            val list = root.opt("aufgaben") as? JSONArray ?: throw BadTask("„aufgaben“ muss eine Liste [ … ] sein.")
            if (list.length() > MAX_IMPORT_TASKS) throw BadTask("Höchstens $MAX_IMPORT_TASKS Aufgaben in einer Datei.")
            val items = (0 until list.length()).map { i -> readTask(list.opt(i), i + 1) }
            items.groupBy { it.id }.values.firstOrNull { it.size > 1 }?.let { same ->
                throw BadTask("Zwei Aufgaben „${same[0].name}“ mit gleichem Plan. Gib einer ein eigenes Feld „id“.")
            }
            TaskImport.Ok(items)
        } catch (e: BadTask) {
            TaskImport.Error(e.message.orEmpty())
        } catch (e: Exception) {
            TaskImport.Error("Die Aufgaben sind kein gültiges JSON.")
        }
    }

    /**
     * Eine Aufgabe; [n] ist ihre Nummer für Fehlermeldungen.
     *
     * @param raw Eintrag aus der JSON-Liste
     * @param n Nummer ab 1
     * @return geprüfte Aufgabe
     */
    private fun readTask(raw: Any?, n: Int): TodoItem {
        val o = raw as? JSONObject ?: throw BadTask("Aufgabe $n: muss ein Objekt { … } sein.")
        val title = text(o, "titel", "Aufgabe $n")
        if (title.isBlank()) throw BadTask("Aufgabe $n: „titel“ fehlt oder ist leer.")
        val where = "Aufgabe $n („$title“)"
        o.keys().forEach { k -> if (k !in fields) throw BadTask("$where: unbekanntes Feld „$k“. Erlaubt: ${fields.joinToString(", ")}.") }
        val level = when (val s = fold(text(o, "stufe", where))) {
            "", "leicht" -> TaskLevel.Easy
            "mittel" -> TaskLevel.Medium
            "schwer" -> TaskLevel.Hard
            else -> throw BadTask("$where: „stufe“ ist „$s“. Erlaubt: leicht, mittel, schwer.")
        }
        val time = text(o, "uhrzeit", where).takeIf { it.isNotBlank() }?.let {
            parseClock(it).takeIf { _ -> Regex("""\d{1,2}:\d{2}""").matches(it) }
                ?: throw BadTask("$where: „uhrzeit“ ist „$it“, erwartet wird eine Uhrzeit wie \"18:00\".")
        }
        val kind = fold(text(o, "wann", where)).ifEmpty { "taeglich" }
        /**
         * @param names Felder, die bei dieser Art nicht erlaubt sind
         */
        fun forbid(vararg names: String) = names.firstOrNull { o.has(it) }?.let { throw BadTask("$where: „$it“ passt nicht zu „wann“: $kind.") }
        val from = date(o, "von", where)
        val to = date(o, "bis", where)
        val plan: TaskPlan
        var skip = emptySet<LocalDate>()
        when (kind) {
            "einmal" -> {
                forbid("tage", "von", "bis", "ausser", "dauer", "woche", "anzahl", "wiederholen")
                plan = TaskPlan.Once(date(o, "datum", where) ?: throw BadTask("$where: „datum“ fehlt (bei „wann“: einmal)."))
            }
            "taeglich", "wochentage" -> {
                forbid("datum", "dauer", "woche", "anzahl", "wiederholen")
                if (from != null && to != null && to.isBefore(from)) throw BadTask("$where: „bis“ liegt vor „von“.")
                skip = dates(o, "ausser", where)
                plan = if (kind == "taeglich") {
                    forbid("tage")
                    TaskPlan.Daily
                } else {
                    val days = o.opt("tage") as? JSONArray ?: throw BadTask("$where: „tage“ fehlt, z. B. [\"sa\", \"so\"].")
                    val set = (0 until days.length()).map { i ->
                        val key = (days.opt(i) as? String)?.trim()?.lowercase()
                        weekdays[key] ?: throw BadTask("$where: Tag „${days.opt(i)}“ unbekannt. Erlaubt: ${weekdays.keys.joinToString(", ")}.")
                    }.toSet()
                    if (set.isEmpty()) throw BadTask("$where: „tage“ braucht mindestens einen Tag.")
                    TaskPlan.Weekdays(set)
                }
            }
            "laenger" -> {
                forbid("datum", "tage", "bis", "ausser")
                val start = from ?: throw BadTask("$where: „von“ fehlt (Beginn, bei „wann“: laenger).")
                val week = bool(o, "woche", where)
                if (week && o.has("dauer")) throw BadTask("$where: entweder „woche“: true oder „dauer“, nicht beides.")
                val length = int(o, "dauer", where, 7)
                if (length !in 1..MAX_SPAN_DAYS) throw BadTask("$where: „dauer“ muss zwischen 1 und $MAX_SPAN_DAYS Tagen liegen.")
                val target = int(o, "anzahl", where, 1)
                if (target !in 1..MAX_SPAN_TARGET) throw BadTask("$where: „anzahl“ muss zwischen 1 und $MAX_SPAN_TARGET liegen.")
                plan = TaskPlan.Span(start, week, if (week) 7 else length, target, bool(o, "wiederholen", where))
            }
            else -> throw BadTask("$where: „wann“ ist „$kind“. Erlaubt: einmal, taeglich, wochentage, laenger.")
        }
        val id = text(o, "id", where).takeIf { it.isNotBlank() }?.let {
            if (!Regex("""[A-Za-z0-9_-]{1,40}""").matches(it)) throw BadTask("$where: „id“ darf nur Buchstaben a–z, Ziffern, - und _ enthalten (höchstens 40).")
            IMPORTED_TASK_PREFIX + it.lowercase()
        } ?: derivedId(title, plan, from)
        val window = plan is TaskPlan.Daily || plan is TaskPlan.Weekdays
        return TodoItem(id, title, time, 0, level, plan, from.takeIf { window }, to.takeIf { window }, skip)
    }

    /**
     * Feste ID aus Titel und Beginn: dieselbe Datei nochmal laden ersetzt die Aufgaben, statt sie zu verdoppeln.
     *
     * @param title Name
     * @param plan Zeitplan
     * @param from Beginn des Zeitraums
     * @return ID mit Import-Präfix
     */
    private fun derivedId(title: String, plan: TaskPlan, from: LocalDate?): String {
        val start = when (plan) {
            is TaskPlan.Once -> plan.date
            is TaskPlan.Span -> plan.start
            else -> from
        }
        val slug = fold(title).replace(Regex("[^a-z0-9]+"), "-").trim('-').take(40).trimEnd('-')
        return IMPORTED_TASK_PREFIX + listOfNotNull(slug.ifEmpty { "aufgabe" }, start?.toString()).joinToString("-")
    }

    /**
     * Klein, ohne Umlaute und Akzente: „Täglich“ = „taeglich“.
     *
     * @param s Text
     * @return vereinfachter Text
     */
    private fun fold(s: String): String {
        val t = s.trim().lowercase().replace("ä", "ae").replace("ö", "oe").replace("ü", "ue").replace("ß", "ss")
        return Normalizer.normalize(t, Normalizer.Form.NFD).replace(Regex("\\p{M}+"), "")
    }

    /**
     * Textfeld, fehlend = leer.
     *
     * @param o Aufgabe
     * @param field Feldname
     * @param where Ortsangabe für die Meldung
     * @return Text
     */
    private fun text(o: JSONObject, field: String, where: String): String = when (val v = o.opt(field)) {
        null, JSONObject.NULL -> ""
        is String -> v.replace(Regex("\\s+"), " ").trim()
        else -> throw BadTask("$where: „$field“ muss Text in Anführungszeichen sein.")
    }

    /**
     * Datumsfeld, fehlend = null.
     *
     * @param o Aufgabe
     * @param field Feldname
     * @param where Ortsangabe für die Meldung
     * @return Datum oder null
     */
    private fun date(o: JSONObject, field: String, where: String): LocalDate? {
        val raw = text(o, field, where).ifBlank { return null }
        return parseDate(raw) ?: throw BadTask("$where: „$field“ ist „$raw“, erwartet wird ein Datum wie \"2026-12-17\" oder \"17.12.2026\".")
    }

    /**
     * Liste von Daten, fehlend = leer.
     *
     * @param o Aufgabe
     * @param field Feldname
     * @param where Ortsangabe für die Meldung
     * @return Daten
     */
    private fun dates(o: JSONObject, field: String, where: String): Set<LocalDate> {
        val raw = o.opt(field) ?: return emptySet()
        val list = raw as? JSONArray ?: throw BadTask("$where: „$field“ muss eine Liste von Daten sein, z. B. [\"2027-01-01\"].")
        return (0 until list.length()).map { i ->
            val t = list.opt(i) as? String ?: throw BadTask("$where: „$field“ enthält etwas anderes als ein Datum.")
            parseDate(t) ?: throw BadTask("$where: „$field“: „$t“ ist kein gültiges Datum.")
        }.toSet()
    }

    /**
     * Ganzzahlfeld, fehlend = [default].
     *
     * @param o Aufgabe
     * @param field Feldname
     * @param where Ortsangabe für die Meldung
     * @param default Wert, wenn das Feld fehlt
     * @return Zahl
     */
    private fun int(o: JSONObject, field: String, where: String, default: Int): Int = when (val v = o.opt(field)) {
        null, JSONObject.NULL -> default
        is Int -> v
        else -> throw BadTask("$where: „$field“ muss eine ganze Zahl sein.")
    }

    /**
     * Ja/Nein-Feld, fehlend = false.
     *
     * @param o Aufgabe
     * @param field Feldname
     * @param where Ortsangabe für die Meldung
     * @return Wert
     */
    private fun bool(o: JSONObject, field: String, where: String): Boolean = when (val v = o.opt(field)) {
        null, JSONObject.NULL -> false
        is Boolean -> v
        else -> throw BadTask("$where: „$field“ muss true oder false sein (ohne Anführungszeichen).")
    }

    /**
     * Importierte Aufgaben übernehmen: gleiche ID ersetzt den Eintrag an seinem Platz (Haken und Fortschritt bleiben,
     * sie hängen an der ID), neue kommen ans Ende, alles andere bleibt.
     *
     * @param existing bisherige Liste
     * @param incoming Aufgaben aus der Datei
     * @return neue Liste und Zählung
     */
    fun mergeTasks(existing: List<TodoItem>, incoming: List<TodoItem>): Pair<List<TodoItem>, TaskMerge> {
        val byId = incoming.associateBy { it.id }
        val replaced = existing.map { byId[it.id] ?: it }
        val known = existing.map { it.id }.toSet()
        val added = incoming.filter { it.id !in known }
        return (replaced + added) to TaskMerge(added.size, incoming.size - added.size)
    }

    /**
     * Meldung nach dem Laden, z. B. „11 Aufgaben übernommen (3 neu, 8 aktualisiert).“
     *
     * @param m Zählung
     * @return Text
     */
    fun taskSummary(m: TaskMerge): String {
        val n = m.added + m.updated
        val head = if (n == 1) "1 Aufgabe übernommen" else "$n Aufgaben übernommen"
        return head + if (m.added > 0 && m.updated > 0) " (${m.added} neu, ${m.updated} aktualisiert)." else "."
    }
}

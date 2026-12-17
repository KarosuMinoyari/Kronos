/*
 * Liest die Wochenplan-JSON-Datei und meldet Fehler.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.defaultPointsFor
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.MAX_BLOCK_POINTS
import de.oscar.tagesplan.global.logik.PlanCodec.validatePlan
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import de.oscar.tagesplan.global.logik.PlanEditing.timeOf
import de.oscar.tagesplan.global.logik.WeekRules.dayName
import de.oscar.tagesplan.global.ui.theme.BlockColors
import java.time.DayOfWeek
import org.json.JSONArray
import org.json.JSONObject

/** Ergebnis beim Lesen eines Wochenplans. */
sealed interface WeekImport {
    /**
     * Datei gelesen.
     *
     * @property week Wochenplan
     */
    data class Ok(val week: WeekPlan) : WeekImport
    /**
     * Datei abgelehnt.
     *
     * @property message Meldungstext
     */
    data class Error(val message: String) : WeekImport
}

/**
 * Interner Abbruch mit Fehlermeldung.
 *
 * @param message Meldungstext
 */
private class Invalid(message: String) : Exception(message)

/** Liest die Wochenplan-JSON-Datei und meldet Fehler. */
object WeekPlanParser {
    /** Aktuelle Format-Version. Version 1 (typ frei, ohne Vorlage) wird weiter gelesen. */
    const val WEEK_FORMAT_VERSION = 2

    private val DayKeys = linkedMapOf(
        "mo" to DayOfWeek.MONDAY, "di" to DayOfWeek.TUESDAY, "mi" to DayOfWeek.WEDNESDAY, "do" to DayOfWeek.THURSDAY,
        "fr" to DayOfWeek.FRIDAY, "sa" to DayOfWeek.SATURDAY, "so" to DayOfWeek.SUNDAY,
    )

    /** Farbnamen für Vorlage-Blöcke: dieselben 15 Blockfarben wie im Editor. */
    private val ColorNames = mapOf(
        "coral" to BlockColors.Coral, "orange" to BlockColors.Orange, "yellow" to BlockColors.Yellow, "lime" to BlockColors.Lime,
        "spring" to BlockColors.Spring, "green" to BlockColors.Green, "teal" to BlockColors.Teal, "cyan" to BlockColors.Cyan,
        "blue" to BlockColors.Blue, "indigo" to BlockColors.Indigo, "violet" to BlockColors.Violet, "purple" to BlockColors.Purple,
        "magenta" to BlockColors.Magenta, "rose" to BlockColors.Rose, "red" to BlockColors.Red,
    )

    /**
     * Liest eine Wochenplan-Datei. Nie eine Ausnahme: Fehler kommen als [WeekImport.Error] mit klarem Text.
     *
     * @param text Text
     * @return Wochenplan oder Fehlertext
     */
    fun parseWeekPlan(text: String): WeekImport = try {
        WeekImport.Ok(readWeek(text))
    } catch (e: Invalid) {
        WeekImport.Error(e.message.orEmpty())
    } catch (e: Exception) {
        WeekImport.Error("Die Datei ist kein gültiges JSON. Bitte Klammern, Kommas und Anführungszeichen prüfen.")
    }

    /**
     * Prüft die Datei und baut den Wochenplan.
     *
     * @param text Text
     * @return Wochenplan
     */
    private fun readWeek(text: String): WeekPlan {
        if (text.isBlank()) throw Invalid("Die Datei ist leer.")
        val root = runCatching { JSONObject(text.trim().removePrefix("﻿")) }.getOrNull()
            ?: throw Invalid("Die Datei ist kein gültiges JSON-Objekt. Sie muss mit { beginnen.")
        val version = root.opt("version") ?: throw Invalid("Feld „version“ fehlt (erwartet: $WEEK_FORMAT_VERSION).")
        if (version != 1 && version != 2) throw Invalid("Unbekannte Version „$version“. Diese App kennt Version 1 und $WEEK_FORMAT_VERSION.")
        val strictTypes = version == 2
        val week = root.opt("wochenplan") as? JSONObject ?: throw Invalid("Feld „wochenplan“ fehlt oder ist kein Objekt.")
        week.keys().forEach { key ->
            if (key !in DayKeys) throw Invalid("Unbekannter Tag „$key“. Erlaubt: ${DayKeys.keys.joinToString(", ")}.")
        }
        return DayKeys.entries.associate { (key, day) ->
            val name = dayName(day)
            day to when (val raw = week.opt(key)) {
                null, JSONObject.NULL -> WeekDay() // fehlender Tag = leerer Tag
                is JSONArray -> WeekDay(readEntries(raw, name, strictTypes))
                is JSONObject -> {
                    raw.keys().forEach { k -> if (k !in setOf("termine", "vorlage", "abend")) throw Invalid("$name: unbekanntes Feld „$k“. Erlaubt: termine, vorlage, abend.") }
                    WeekDay(
                        entries = readEntries(listOrEmpty(raw, "termine", name), name, strictTypes),
                        template = raw.opt("vorlage")?.takeIf { it != JSONObject.NULL }?.let {
                            readTemplate(it as? JSONArray ?: throw Invalid("$name: „vorlage“ muss eine Liste [ … ] sein."), "$name, Vorlage") { i -> "$name, Vorlage-Block $i" }
                        },
                        evening = raw.opt("abend")?.takeIf { it != JSONObject.NULL }?.let {
                            readEvening(it as? JSONObject ?: throw Invalid("$name: „abend“ muss ein Objekt { … } sein."), name)
                        },
                    )
                }
                else -> throw Invalid("$name: „$key“ muss eine Liste [ … ] oder ein Objekt { \"termine\": …, \"vorlage\": … } sein.")
            }
        }
    }

    /**
     * Liest ein Listenfeld, fehlend = leer.
     *
     * @param o Objekt aus der Datei
     * @param field Name des JSON-Felds
     * @param day betroffener Tag
     * @return Liste
     */
    private fun listOrEmpty(o: JSONObject, field: String, day: String): JSONArray = when (val v = o.opt(field)) {
        null, JSONObject.NULL -> JSONArray()
        is JSONArray -> v
        else -> throw Invalid("$day: „$field“ muss eine Liste [ … ] sein.")
    }

    /**
     * Liest und prüft die Termine eines Tages.
     *
     * @param list Liste aus der Datei
     * @param day betroffener Tag
     * @param strictTypes true = Termin-Art ist Pflicht (Format 2)
     * @return Termine nach Beginn sortiert
     */
    private fun readEntries(list: JSONArray, day: String, strictTypes: Boolean): List<WeekEntry> {
        val entries = (0 until list.length()).map { i ->
            val where = "$day, Termin ${i + 1}"
            val o = list.opt(i) as? JSONObject ?: throw Invalid("$where: muss ein Objekt { … } sein.")
            val from = readClock(o, "von", where, allowMidnightEnd = false)
            val to = readClock(o, "bis", where, allowMidnightEnd = true)
            if (to <= from) throw Invalid("$where: „bis“ (${clock(to)}) muss nach „von“ (${clock(from)}) liegen.")
            val typeText = readText(o, "typ", where)
            val type = WeekType.of(typeText)
            if (strictTypes && type == null) {
                throw Invalid("$where: „typ“ ist „$typeText“. Erlaubt: ${WeekType.entries.joinToString(", ") { it.key }}.")
            }
            // Bei festen Typen darf der Titel fehlen, dann heißt der Termin wie sein Typ (z. B. „Pause“).
            val title = readText(o, "titel", where).ifBlank { type?.label.orEmpty() }
            if (title.isBlank()) throw Invalid("$where: „titel“ fehlt oder ist leer.")
            WeekEntry(from, to, title, readText(o, "ort", where), type?.key ?: typeText)
        }.sortedBy { it.fromMin }
        entries.zipWithNext().firstOrNull { (a, b) -> b.fromMin < a.toMin }?.let { (a, b) ->
            throw Invalid("$day: „${a.title}“ (${clock(a.fromMin)}–${clock(a.toMin)}) überschneidet sich mit „${b.title}“ (${clock(b.fromMin)}–${clock(b.toMin)}).")
        }
        return entries
    }

    /**
     * „abend“: { "ab": "19:00", "standard": "zuhause", "varianten": { "zuhause": [ … ], "mensa": [ … ] } }.
     *
     * @param o Objekt aus der Datei
     * @param day betroffener Tag
     * @return Abend-Wahl
     */
    private fun readEvening(o: JSONObject, day: String): Evening {
        val where = "$day, Abend"
        o.keys().forEach { k -> if (k !in setOf("ab", "standard", "varianten")) throw Invalid("$where: unbekanntes Feld „$k“. Erlaubt: ab, standard, varianten.") }
        val from = readClock(o, "ab", where, allowMidnightEnd = false)
        val raw = o.opt("varianten") as? JSONObject ?: throw Invalid("$where: „varianten“ fehlt oder ist kein Objekt { \"name\": [ … ] }.")
        if (raw.length() == 0) throw Invalid("$where: „varianten“ ist leer, mindestens eine Variante nötig.")
        val variants = linkedMapOf<String, List<PlanBlock>>()
        raw.keys().forEach { key ->
            val name = key.trim()
            if (name.isEmpty()) throw Invalid("$where: eine Variante hat keinen Namen.")
            val label = "$where „$name“"
            val list = raw.opt(key) as? JSONArray ?: throw Invalid("$label: muss eine Liste von Blöcken [ … ] sein.")
            val blocks = readTemplate(list, label) { i -> "$label, Block $i" }
            blocks.firstOrNull { minuteOf(it.start) < from }?.let {
                throw Invalid("$label: „${it.title}“ beginnt um ${formatClock(it.start)}, vor „ab“ (${clock(from)}).")
            }
            variants[name] = blocks
        }
        val default = readText(o, "standard", where)
        if (default !in variants) {
            throw Invalid("$where: „standard“ ist „$default“, muss eine der Varianten sein: ${variants.keys.joinToString(", ")}.")
        }
        return Evening(from, default, variants)
    }

    /**
     * Vorlage = Tagesplan wie im Editor: Blöcke mit Startzeit, jeder läuft bis zum nächsten (auch über Mitternacht).
     *
     * @param list Liste aus der Datei
     * @param label Beschriftung
     * @param whereOf liefert die Ortsangabe zu einem Block
     * @return Blöcke
     */
    private fun readTemplate(list: JSONArray, label: String, whereOf: (Int) -> String): List<PlanBlock> {
        val blocks = (0 until list.length()).map { i ->
            val where = whereOf(i + 1)
            val o = list.opt(i) as? JSONObject ?: throw Invalid("$where: muss ein Objekt { … } sein.")
            val start = timeOf(readClock(o, "start", where, allowMidnightEnd = false))
            val title = readText(o, "titel", where)
            if (title.isBlank()) throw Invalid("$where: „titel“ fehlt oder ist leer.")
            val colorName = readText(o, "farbe", where)
            val color = if (colorName.isBlank()) BlockColors.All[i % BlockColors.All.size]
            else ColorNames[colorName.lowercase()] ?: throw Invalid("$where: Farbe „$colorName“ unbekannt. Erlaubt: ${ColorNames.keys.joinToString(", ")}.")
            val points = when (val p = o.opt("punkte")) {
                null, JSONObject.NULL -> defaultPointsFor(title)
                is Int -> p.takeIf { it in 0..MAX_BLOCK_POINTS } ?: throw Invalid("$where: „punkte“ muss zwischen 0 und $MAX_BLOCK_POINTS liegen.")
                else -> throw Invalid("$where: „punkte“ muss eine ganze Zahl sein.")
            }
            val alarm = when (val a = o.opt("wecker")) {
                null, JSONObject.NULL -> false
                is Boolean -> a
                else -> throw Invalid("$where: „wecker“ muss true oder false sein (ohne Anführungszeichen).")
            }
            PlanBlock(title, start, readText(o, "hinweis", where).ifBlank { null }, color, points, alarm)
        }
        validatePlan(blocks)?.let { throw Invalid("$label: $it") }
        return blocks.sortedBy { it.start }
    }

    /**
     * "HH:MM" streng; "24:00" bzw. "00:00" nur als Ende (= Mitternacht, 1440).
     *
     * @param o Objekt aus der Datei
     * @param field Name des JSON-Felds
     * @param where Ortsangabe für Fehlermeldungen
     * @param allowMidnightEnd true = „24:00“ als Ende erlaubt
     * @return Minuten seit Mitternacht
     */
    private fun readClock(o: JSONObject, field: String, where: String, allowMidnightEnd: Boolean): Int {
        val raw = o.opt(field) as? String ?: throw Invalid("$where: „$field“ fehlt (Uhrzeit wie \"08:00\").")
        val match = Regex("""(\d{1,2}):(\d{2})""").matchEntire(raw.trim())
            ?: throw Invalid("$where: „$field“ ist „$raw“, erwartet wird eine Uhrzeit wie \"08:00\".")
        val h = match.groupValues[1].toInt()
        val m = match.groupValues[2].toInt()
        if (allowMidnightEnd && m == 0 && (h == 24 || h == 0)) return DAY_MINUTES
        if (h !in 0..23 || m !in 0..59) throw Invalid("$where: „$field“ ist „$raw“, keine gültige Uhrzeit.")
        return h * 60 + m
    }

    /**
     * Liest ein Textfeld ohne Zeilenumbrüche.
     *
     * @param o Objekt aus der Datei
     * @param field Name des JSON-Felds
     * @param where Ortsangabe für Fehlermeldungen
     * @return Text, leer wenn nicht vorhanden
     */
    private fun readText(o: JSONObject, field: String, where: String): String = when (val v = o.opt(field)) {
        null, JSONObject.NULL -> ""
        is String -> v.replace(Regex("\\s+"), " ").trim()
        else -> throw Invalid("$where: „$field“ muss Text in Anführungszeichen sein.")
    }

    /**
     * Minute als Uhrzeit-Text, Tagesende als „24:00“.
     *
     * @param minute Minute seit Mitternacht
     * @return Text
     */
    private fun clock(minute: Int) = if (minute == DAY_MINUTES) "24:00" else formatClock(timeOf(minute))
}

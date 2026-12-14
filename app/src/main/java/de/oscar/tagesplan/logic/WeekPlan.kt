package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.ui.theme.BlockColors
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek

/*
 * Wochenplan-Import (Format in docs/wochenplan-format.md). Jeder Wochentag hat eigene Termine; sie werden über den
 * normalen Tagesplan gelegt. Ein leerer Tag zeigt den normalen Tagesplan. Nichts Persönliches im Code.
 */

/** Ein Termin: [fromMin] bis [toMin] in Minuten seit Mitternacht (toMin bis 1440 = 24:00). */
data class WeekEntry(val fromMin: Int, val toMin: Int, val title: String, val place: String = "", val type: String = "")

/** Termine je Wochentag, jeder Tag nach Beginn sortiert und ohne Überschneidung. */
typealias WeekPlan = Map<DayOfWeek, List<WeekEntry>>

sealed interface WeekImport {
    data class Ok(val week: WeekPlan) : WeekImport
    data class Error(val message: String) : WeekImport
}

const val WEEK_FORMAT_VERSION = 1

private val DayKeys = linkedMapOf(
    "mo" to DayOfWeek.MONDAY, "di" to DayOfWeek.TUESDAY, "mi" to DayOfWeek.WEDNESDAY, "do" to DayOfWeek.THURSDAY,
    "fr" to DayOfWeek.FRIDAY, "sa" to DayOfWeek.SATURDAY, "so" to DayOfWeek.SUNDAY,
)
private val DayNames = mapOf(
    DayOfWeek.MONDAY to "Montag", DayOfWeek.TUESDAY to "Dienstag", DayOfWeek.WEDNESDAY to "Mittwoch",
    DayOfWeek.THURSDAY to "Donnerstag", DayOfWeek.FRIDAY to "Freitag", DayOfWeek.SATURDAY to "Samstag", DayOfWeek.SUNDAY to "Sonntag",
)

fun dayName(day: DayOfWeek): String = DayNames.getValue(day)

private class Invalid(message: String) : Exception(message)

/** Liest eine Wochenplan-Datei. Nie eine Ausnahme: Fehler kommen als [WeekImport.Error] mit klarem Text. */
fun parseWeekPlan(text: String): WeekImport = try {
    WeekImport.Ok(readWeek(text))
} catch (e: Invalid) {
    WeekImport.Error(e.message.orEmpty())
} catch (e: Exception) {
    WeekImport.Error("Die Datei ist kein gültiges JSON. Bitte Klammern, Kommas und Anführungszeichen prüfen.")
}

private fun readWeek(text: String): WeekPlan {
    if (text.isBlank()) throw Invalid("Die Datei ist leer.")
    val root = runCatching { JSONObject(text.trim().removePrefix("﻿")) }.getOrNull()
        ?: throw Invalid("Die Datei ist kein gültiges JSON-Objekt. Sie muss mit { beginnen.")
    val version = root.opt("version") ?: throw Invalid("Feld „version“ fehlt (erwartet: $WEEK_FORMAT_VERSION).")
    if (version != WEEK_FORMAT_VERSION) throw Invalid("Unbekannte Version „$version“. Diese App kennt Version $WEEK_FORMAT_VERSION.")
    val week = root.opt("wochenplan") as? JSONObject ?: throw Invalid("Feld „wochenplan“ fehlt oder ist kein Objekt.")
    week.keys().forEach { key ->
        if (key !in DayKeys) throw Invalid("Unbekannter Tag „$key“. Erlaubt: ${DayKeys.keys.joinToString(", ")}.")
    }
    return DayKeys.entries.associate { (key, day) ->
        val raw = week.opt(key)
        val list = when (raw) {
            null, JSONObject.NULL -> JSONArray() // fehlender Tag = leerer Tag
            is JSONArray -> raw
            else -> throw Invalid("${dayName(day)}: „$key“ muss eine Liste [ … ] sein.")
        }
        day to readDay(list, dayName(day))
    }
}

private fun readDay(list: JSONArray, day: String): List<WeekEntry> {
    val entries = (0 until list.length()).map { i ->
        val where = "$day, Eintrag ${i + 1}"
        val o = list.opt(i) as? JSONObject ?: throw Invalid("$where: muss ein Objekt { … } sein.")
        val from = readClock(o, "von", where, allowMidnightEnd = false)
        val to = readClock(o, "bis", where, allowMidnightEnd = true)
        if (to <= from) throw Invalid("$where: „bis“ (${clock(to)}) muss nach „von“ (${clock(from)}) liegen.")
        val title = readText(o, "titel", where)
        if (title.isBlank()) throw Invalid("$where: „titel“ fehlt oder ist leer.")
        WeekEntry(from, to, title, readText(o, "ort", where), readText(o, "typ", where))
    }.sortedBy { it.fromMin }
    entries.zipWithNext().firstOrNull { (a, b) -> b.fromMin < a.toMin }?.let { (a, b) ->
        throw Invalid("$day: „${a.title}“ (${clock(a.fromMin)}–${clock(a.toMin)}) überschneidet sich mit „${b.title}“ (${clock(b.fromMin)}–${clock(b.toMin)}).")
    }
    return entries
}

/** "HH:MM" streng; "24:00" bzw. "00:00" nur als Ende (= Mitternacht, 1440). */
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

private fun readText(o: JSONObject, field: String, where: String): String = when (val v = o.opt(field)) {
    null, JSONObject.NULL -> ""
    is String -> v.replace(Regex("\\s+"), " ").trim()
    else -> throw Invalid("$where: „$field“ muss Text in Anführungszeichen sein.")
}

private fun clock(minute: Int) = if (minute == DAY_MINUTES) "24:00" else formatClock(timeOf(minute))

/**
 * Tagesplan für einen Tag: [entries] werden über [base] gelegt. Ein Termin ersetzt in seiner Zeit den normalen Plan;
 * an seinem Ende geht der Block weiter, der dort ohnehin laufen würde. Ohne Termine bleibt [base] unverändert.
 * Fortsetzungen eines Blocks, der vorher schon zu sehen ist, bringen keine Punkte (sonst doppelt).
 */
fun planForDay(base: List<PlanBlock>, entries: List<WeekEntry>): List<PlanBlock> {
    if (entries.isEmpty() || base.isEmpty()) return base
    val blocks = base.sortedBy { it.start }
    fun covered(minute: Int) = entries.any { minute >= it.fromMin && minute < it.toMin }
    fun activeAt(minute: Int) = blocks.lastOrNull { minuteOf(it.start) <= minute } ?: blocks.last()
    val kept = blocks.filter { !covered(minuteOf(it.start)) }
    val starts = (kept.map { minuteOf(it.start) } + entries.map { it.fromMin }).toSet()
    val resumed = entries.map { it.toMin % DAY_MINUTES }.distinct()
        .filter { it !in starts && !covered(it) }
        .map { m ->
            val b = activeAt(m)
            b.copy(start = timeOf(m), points = if (b in kept) 0 else b.points)
        }
    val added = entries.map { e ->
        PlanBlock(
            title = e.title,
            start = timeOf(e.fromMin),
            hint = listOf(e.place, e.type).filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null },
            color = colorFor(e.type.ifBlank { e.title }),
        )
    }
    return (kept + added + resumed).sortedBy { it.start }
}

/** Gleicher Typ = gleiche Farbe, unabhängig von Groß-/Kleinschreibung. */
private fun colorFor(key: String) = BlockColors.All[Math.floorMod(key.trim().lowercase().hashCode(), BlockColors.All.size)]

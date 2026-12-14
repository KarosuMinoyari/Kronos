package de.oscar.tagesplan.logic

import androidx.compose.ui.graphics.Color
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.defaultPointsFor
import de.oscar.tagesplan.ui.theme.BlockColors
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDateTime

/*
 * Wochenplan-Import (Format in docs/wochenplan-format.md). Jeder Wochentag hat eigene Termine; sie werden über den
 * Tagesplan des Tages gelegt. Hat der Tag eine eigene Vorlage, ist sie der Tagesplan dieses Tages (statt des normalen).
 * Ein leerer Tag zeigt den normalen Tagesplan. Nichts Persönliches im Code.
 */

/** Ein Termin: [fromMin] bis [toMin] in Minuten seit Mitternacht (toMin bis 1440 = 24:00). */
data class WeekEntry(val fromMin: Int, val toMin: Int, val title: String, val place: String = "", val type: String = "")

/** Ein Wochentag: Termine (nach Beginn sortiert, ohne Überschneidung) und optional ein eigener Tagesplan. */
data class WeekDay(val entries: List<WeekEntry> = emptyList(), val template: List<PlanBlock>? = null)

typealias WeekPlan = Map<DayOfWeek, WeekDay>

/** Feste Termin-Arten (ab Format-Version 2 Pflicht), jede mit eigener Farbe und Beschriftung. */
enum class WeekType(val key: String, val label: String, val color: Color) {
    Uni("uni", "Uni", BlockColors.Blue),
    Pause("pause", "Pause", Color(0xFF8A93A3)),
    Mensa("mensa", "Mensa", BlockColors.Orange),
    Nachhilfe("nachhilfe", "Nachhilfe", BlockColors.Violet);

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

sealed interface WeekImport {
    data class Ok(val week: WeekPlan) : WeekImport
    data class Error(val message: String) : WeekImport
}

/** Aktuelle Format-Version. Version 1 (typ frei, ohne Vorlage) wird weiter gelesen. */
const val WEEK_FORMAT_VERSION = 2

private val DayKeys = linkedMapOf(
    "mo" to DayOfWeek.MONDAY, "di" to DayOfWeek.TUESDAY, "mi" to DayOfWeek.WEDNESDAY, "do" to DayOfWeek.THURSDAY,
    "fr" to DayOfWeek.FRIDAY, "sa" to DayOfWeek.SATURDAY, "so" to DayOfWeek.SUNDAY,
)
private val DayNames = mapOf(
    DayOfWeek.MONDAY to "Montag", DayOfWeek.TUESDAY to "Dienstag", DayOfWeek.WEDNESDAY to "Mittwoch",
    DayOfWeek.THURSDAY to "Donnerstag", DayOfWeek.FRIDAY to "Freitag", DayOfWeek.SATURDAY to "Samstag", DayOfWeek.SUNDAY to "Sonntag",
)

/** Farbnamen für Vorlage-Blöcke: dieselben 15 Blockfarben wie im Editor. */
private val ColorNames = mapOf(
    "coral" to BlockColors.Coral, "orange" to BlockColors.Orange, "yellow" to BlockColors.Yellow, "lime" to BlockColors.Lime,
    "spring" to BlockColors.Spring, "green" to BlockColors.Green, "teal" to BlockColors.Teal, "cyan" to BlockColors.Cyan,
    "blue" to BlockColors.Blue, "indigo" to BlockColors.Indigo, "violet" to BlockColors.Violet, "purple" to BlockColors.Purple,
    "magenta" to BlockColors.Magenta, "rose" to BlockColors.Rose, "red" to BlockColors.Red,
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
                raw.keys().forEach { k -> if (k != "termine" && k != "vorlage") throw Invalid("$name: unbekanntes Feld „$k“. Erlaubt: termine, vorlage.") }
                WeekDay(
                    entries = readEntries(listOrEmpty(raw, "termine", name), name, strictTypes),
                    template = raw.opt("vorlage")?.takeIf { it != JSONObject.NULL }?.let {
                        readTemplate(it as? JSONArray ?: throw Invalid("$name: „vorlage“ muss eine Liste [ … ] sein."), name)
                    },
                )
            }
            else -> throw Invalid("$name: „$key“ muss eine Liste [ … ] oder ein Objekt { \"termine\": …, \"vorlage\": … } sein.")
        }
    }
}

private fun listOrEmpty(o: JSONObject, field: String, day: String): JSONArray = when (val v = o.opt(field)) {
    null, JSONObject.NULL -> JSONArray()
    is JSONArray -> v
    else -> throw Invalid("$day: „$field“ muss eine Liste [ … ] sein.")
}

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

/** Vorlage = Tagesplan wie im Editor: Blöcke mit Startzeit, jeder läuft bis zum nächsten (auch über Mitternacht). */
private fun readTemplate(list: JSONArray, day: String): List<PlanBlock> {
    val blocks = (0 until list.length()).map { i ->
        val where = "$day, Vorlage-Block ${i + 1}"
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
    validatePlan(blocks)?.let { throw Invalid("$day, Vorlage: $it") }
    return blocks.sortedBy { it.start }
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

/** Plan für einen Wochentag: Vorlage des Tages (sonst [base]) mit den Terminen darüber. Ohne Wochenplan = [base]. */
fun WeekPlan?.planFor(base: List<PlanBlock>, day: DayOfWeek): List<PlanBlock> {
    val d = this?.get(day) ?: return base
    return planForDay(d.template ?: base, d.entries)
}

/**
 * Tagesplan für einen Tag: [entries] werden über [base] gelegt. Ein Termin ersetzt in seiner Zeit den Plan;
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
        val type = WeekType.of(e.type)
        PlanBlock(
            title = e.title,
            start = timeOf(e.fromMin),
            // Typ als Beschriftung nur, wenn er nicht schon der Titel ist („Pause“ · „Pause“).
            hint = listOfNotNull(e.place, if (type != null) type.label.takeIf { it != e.title } else e.type)
                .filter { it.isNotBlank() }.joinToString(" · ").ifBlank { null },
            color = type?.color ?: colorFor(e.type.ifBlank { e.title }),
        )
    }
    return (kept + added + resumed).sortedBy { it.start }
}

/** Freie Typen (Version 1): gleicher Typ = gleiche Farbe, unabhängig von Groß-/Kleinschreibung. */
private fun colorFor(key: String) = BlockColors.All[Math.floorMod(key.trim().lowercase().hashCode(), BlockColors.All.size)]

/**
 * Nächster Block-Wecker nach [now]: Ende (= Start des nächsten Blocks) jedes Vorlage-Blocks mit „wecker“,
 * nur an dem Wochentag, dessen Vorlage den Block hat. Der letzte Block endet am Folgetag beim ersten.
 */
fun nextBlockAlarm(week: WeekPlan?, now: LocalDateTime): LocalDateTime? = week?.let {
    (-1L..7L).flatMap { offset ->
        val date = now.toLocalDate().plusDays(offset)
        val blocks = week[date.dayOfWeek]?.template.orEmpty()
        blocks.indices.filter { blocks[it].alarm }.map { i ->
            val end = blocks[(i + 1) % blocks.size].start
            date.atTime(end).let { if (end <= blocks[i].start) it.plusDays(1) else it }
        }
    }.filter { it.isAfter(now) }.minOrNull()
}

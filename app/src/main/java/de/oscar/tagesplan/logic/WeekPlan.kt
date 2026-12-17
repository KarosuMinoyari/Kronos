package de.oscar.tagesplan.logic

import androidx.compose.ui.graphics.Color
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.defaultPointsFor
import de.oscar.tagesplan.ui.theme.BlockColors
import org.json.JSONArray
import org.json.JSONObject
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.format.DateTimeFormatter
import java.time.temporal.ChronoUnit

/*
 * Wochenplan-Import (Format in docs/wochenplan-format.md). Jeder Wochentag hat eigene Termine; sie werden über den
 * Tagesplan des Tages gelegt. Hat der Tag eine eigene Vorlage, ist sie der Tagesplan dieses Tages (statt des normalen).
 * Ein leerer Tag zeigt den normalen Tagesplan. Seit Version 3 zusätzlich einzelne Daten und Zeiträume („daten“) und ein
 * Gültigkeitszeitraum der Wochentage („zeitraum“). Nichts Persönliches im Code.
 */

/** Ein Termin: [fromMin] bis [toMin] in Minuten seit Mitternacht (toMin bis 1440 = 24:00). */
data class WeekEntry(val fromMin: Int, val toMin: Int, val title: String, val place: String = "", val type: String = "")

/** Ein Wochentag: Termine (nach Beginn sortiert, ohne Überschneidung), optional ein eigener Tagesplan und eine Abend-Wahl. */
data class WeekDay(val entries: List<WeekEntry> = emptyList(), val template: List<PlanBlock>? = null, val evening: Evening? = null)

/**
 * Abend-Wahl eines Tages (Feld „abend“): ab [fromMin] gelten statt der Vorlage-Blöcke die Blöcke der gewählten Variante.
 * Namen und Blöcke kommen komplett aus der Datei; [default] gilt ohne Wahl.
 */
data class Evening(val fromMin: Int, val default: String, val variants: Map<String, List<PlanBlock>>) {
    /** Gültige Wahl, sonst [default]. */
    fun pick(choice: String?): String = choice?.takeIf { it in variants } ?: default
}

/** Anzeigename einer Variante: Schlüssel aus der Datei mit großem Anfangsbuchstaben („zuhause“ → „Zuhause“). */
fun variantLabel(key: String) = key.replaceFirstChar { it.titlecase() }

/** Wie ein Eintrag unter „daten“ mit dem Wochentag umgeht. */
enum class DateMode(val key: String) {
    /** Termine kommen zum Wochentag dazu (überschneidende Termine des Wochentags fallen weg), Vorlage/Abend ersetzen nur, wenn angegeben. */
    Add("ergaenzen"),
    /** Der Wochentag gilt an diesem Datum nicht; nur was der Eintrag selbst hat (leer = normaler Tagesplan). */
    Replace("ersetzen");

    companion object {
        fun of(key: String) = entries.firstOrNull { it.key == key.trim().lowercase().replace("ä", "ae") }
    }
}

/**
 * Eintrag unter „daten“: gilt von [from] bis [to] (ein einzelner Tag: beide gleich). [like]: statt des eigenen
 * Wochentags gilt dieser (z. B. ein Feiertag wie Sonntag). [key] ist der Schlüssel aus der Datei.
 */
data class DateEntry(
    val key: String,
    val from: LocalDate,
    val to: LocalDate,
    val day: WeekDay = WeekDay(),
    val mode: DateMode = DateMode.Add,
    val like: DayOfWeek? = null,
    val note: String = "",
) {
    val span: Long get() = ChronoUnit.DAYS.between(from, to)
    fun covers(date: LocalDate) = !date.isBefore(from) && !date.isAfter(to)
    fun overlaps(o: DateEntry) = !to.isBefore(o.from) && !o.to.isBefore(from)
    /** Liegt ganz in [o] und ist kürzer: dann gilt dieser Eintrag vor [o]. */
    fun nestedIn(o: DateEntry) = span < o.span && !from.isBefore(o.from) && !to.isAfter(o.to)
}

/**
 * Wochenplan: [days] je Wochentag (gilt nur in [validFrom]..[validTo], wenn angegeben), dazu einzelne Daten [dates].
 * Ein Datum geht dem Wochentag vor; liegen zwei Einträge übereinander, gilt der kürzere.
 */
data class WeekPlan(
    val days: Map<DayOfWeek, WeekDay> = emptyMap(),
    val dates: List<DateEntry> = emptyList(),
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    fun inPeriod(date: LocalDate) = (validFrom == null || !date.isBefore(validFrom)) && (validTo == null || !date.isAfter(validTo))

    /** Eintrag unter „daten“, der an [date] gilt (der kürzeste, falls mehrere). */
    fun dateEntry(date: LocalDate): DateEntry? = dates.filter { it.covers(date) }.minByOrNull { it.span }

    /** Was an [date] gilt: Datum vor Wochentag; null = normaler Tagesplan ohne Termine. */
    fun dayOn(date: LocalDate): WeekDay? {
        val weekday = days[date.dayOfWeek]?.takeIf { inPeriod(date) }
        val e = dateEntry(date) ?: return weekday
        if (e.mode == DateMode.Replace) return e.day
        val base = e.like?.let { days[it] } ?: weekday ?: return e.day
        return WeekDay(
            entries = (base.entries.filter { b -> e.day.entries.none { it.fromMin < b.toMin && b.fromMin < it.toMin } } + e.day.entries).sortedBy { it.fromMin },
            template = e.day.template ?: base.template,
            evening = e.day.evening ?: base.evening,
        )
    }
}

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
    /** [hasWeek]: die Datei hatte Wochentage („wochenplan“); [newDates]: so viele Einträge unter „daten“ hatte sie. */
    data class Ok(val week: WeekPlan, val hasWeek: Boolean = true, val newDates: Int = 0) : WeekImport
    data class Error(val message: String) : WeekImport
}

/** Aktuelle Format-Version. Version 1 (typ frei, ohne Vorlage) und 2 (ohne „daten“) werden weiter gelesen. */
const val WEEK_FORMAT_VERSION = 3

/** Längster Zeitraum eines Eintrags unter „daten“ (Tage). */
const val MAX_DATE_SPAN_DAYS = 366

/** Vergangene Einträge unter „daten“ bleiben so lange gespeichert (Rating rückwirkend bis 30 Tage), dann fallen sie beim nächsten Import weg. */
const val KEEP_PAST_DATES_DAYS = 40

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

private val ShortDay = mapOf(
    DayOfWeek.MONDAY to "Mo", DayOfWeek.TUESDAY to "Di", DayOfWeek.WEDNESDAY to "Mi", DayOfWeek.THURSDAY to "Do",
    DayOfWeek.FRIDAY to "Fr", DayOfWeek.SATURDAY to "Sa", DayOfWeek.SUNDAY to "So",
)
private val DateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")

/** „Do 17.12.2026“ bzw. „Mo 21.12.2026 – Mi 06.01.2027“. */
fun dateLabel(from: LocalDate, to: LocalDate = from): String {
    fun one(d: LocalDate) = ShortDay.getValue(d.dayOfWeek) + " " + d.format(DateFmt)
    return if (from == to) one(from) else one(from) + " – " + one(to)
}

private class Invalid(message: String) : Exception(message)

/** Liest eine Wochenplan-Datei. Nie eine Ausnahme: Fehler kommen als [WeekImport.Error] mit klarem Text. */
fun parseWeekPlan(text: String): WeekImport = try {
    readWeek(text)
} catch (e: Invalid) {
    WeekImport.Error(e.message.orEmpty())
} catch (e: Exception) {
    WeekImport.Error("Die Datei ist kein gültiges JSON. Bitte Klammern, Kommas und Anführungszeichen prüfen.")
}

private fun readWeek(text: String): WeekImport.Ok {
    if (text.isBlank()) throw Invalid("Die Datei ist leer.")
    val root = runCatching { JSONObject(text.trim().removePrefix("\uFEFF")) }.getOrNull()
        ?: throw Invalid("Die Datei ist kein gültiges JSON-Objekt. Sie muss mit { beginnen.")
    val version = root.opt("version") ?: throw Invalid("Feld „version“ fehlt (erwartet: $WEEK_FORMAT_VERSION).")
    if (version != 1 && version != 2 && version != 3) throw Invalid("Unbekannte Version „$version“. Diese App kennt Version 1 bis $WEEK_FORMAT_VERSION.")
    val strictTypes = version != 1
    if (version == 3) {
        root.keys().forEach { k ->
            // „aufgaben“ liest parseTaskImport (eigene Aufgaben), hier nur erlaubt.
            if (k !in setOf("version", "wochenplan", "zeitraum", "daten", "aufgaben")) throw Invalid("Unbekanntes Feld „$k“. Erlaubt: version, wochenplan, zeitraum, daten, aufgaben.")
        }
        if (!root.has("wochenplan") && !root.has("daten")) throw Invalid("Weder „wochenplan“ noch „daten“ vorhanden.")
    } else {
        listOf("daten", "zeitraum").firstOrNull { root.has(it) }?.let { throw Invalid("„$it“ gibt es erst ab Version 3. Bitte \"version\": 3 eintragen.") }
    }
    val hasWeek = root.has("wochenplan") && root.opt("wochenplan") != JSONObject.NULL
    val days = if (!hasWeek && version == 3) emptyMap() else {
        val week = root.opt("wochenplan") as? JSONObject ?: throw Invalid("Feld „wochenplan“ fehlt oder ist kein Objekt.")
        week.keys().forEach { key ->
            if (key !in DayKeys) throw Invalid("Unbekannter Tag „$key“. Erlaubt: ${DayKeys.keys.joinToString(", ")}.")
        }
        DayKeys.entries.associate { (key, day) ->
            val name = dayName(day)
            day to when (val raw = week.opt(key)) {
                null, JSONObject.NULL -> WeekDay() // fehlender Tag = leerer Tag
                is JSONArray -> WeekDay(readEntries(raw, name, strictTypes))
                is JSONObject -> readDay(raw, name, strictTypes, setOf("termine", "vorlage", "abend")).first
                else -> throw Invalid("$name: „$key“ muss eine Liste [ … ] oder ein Objekt { \"termine\": …, \"vorlage\": … } sein.")
            }
        }
    }
    val (validFrom, validTo) = readPeriod(root.opt("zeitraum"))
    val dates = readDates(root.opt("daten"), strictTypes)
    return WeekImport.Ok(WeekPlan(days, dates, validFrom, validTo), hasWeek = hasWeek, newDates = dates.size)
}

/** Tag in Objekt-Form: Termine, Vorlage, Abend (und bei Daten weitere Felder, die der Aufrufer liest). */
private fun readDay(raw: JSONObject, name: String, strictTypes: Boolean, allowed: Set<String>): Pair<WeekDay, JSONObject> {
    raw.keys().forEach { k -> if (k !in allowed) throw Invalid("$name: unbekanntes Feld „$k“. Erlaubt: ${allowed.joinToString(", ")}.") }
    return WeekDay(
        entries = readEntries(listOrEmpty(raw, "termine", name), name, strictTypes),
        template = raw.opt("vorlage")?.takeIf { it != JSONObject.NULL }?.let {
            readTemplate(it as? JSONArray ?: throw Invalid("$name: „vorlage“ muss eine Liste [ … ] sein."), "$name, Vorlage") { i -> "$name, Vorlage-Block $i" }
        },
        evening = raw.opt("abend")?.takeIf { it != JSONObject.NULL }?.let {
            readEvening(it as? JSONObject ?: throw Invalid("$name: „abend“ muss ein Objekt { … } sein."), name)
        },
    ) to raw
}

/** „zeitraum“: { "von": "2026-09-14", "bis": "2026-12-23" }, beide optional. */
private fun readPeriod(raw: Any?): Pair<LocalDate?, LocalDate?> {
    if (raw == null || raw == JSONObject.NULL) return null to null
    val o = raw as? JSONObject ?: throw Invalid("„zeitraum“ muss ein Objekt { \"von\": …, \"bis\": … } sein.")
    o.keys().forEach { k -> if (k !in setOf("von", "bis")) throw Invalid("Zeitraum: unbekanntes Feld „$k“. Erlaubt: von, bis.") }
    fun date(field: String) = o.opt(field)?.takeIf { it != JSONObject.NULL }?.let {
        parseDate(it as? String ?: throw Invalid("Zeitraum: „$field“ muss ein Datum in Anführungszeichen sein."))
            ?: throw Invalid("Zeitraum: „$field“ ist „$it“, erwartet wird ein Datum wie \"2026-12-17\" oder \"17.12.2026\".")
    }
    val from = date("von")
    val to = date("bis")
    if (from == null && to == null) throw Invalid("Zeitraum: „von“ oder „bis“ angeben.")
    if (from != null && to != null && to.isBefore(from)) throw Invalid("Zeitraum: „bis“ liegt vor „von“.")
    return from to to
}

/** „daten“: { "2026-12-17": … , "2026-12-21 bis 2027-01-06": … }. */
private fun readDates(raw: Any?, strictTypes: Boolean): List<DateEntry> {
    if (raw == null || raw == JSONObject.NULL) return emptyList()
    val o = raw as? JSONObject ?: throw Invalid("„daten“ muss ein Objekt { \"2026-12-17\": … } sein.")
    val list = o.keys().asSequence().toList().map { key ->
        val (from, to) = parseDateKey(key)
        val name = dateLabel(from, to)
        when (val v = o.opt(key)) {
            is JSONArray -> DateEntry(key, from, to, WeekDay(readEntries(v, name, strictTypes)))
            is JSONObject -> {
                val (day, obj) = readDay(v, name, strictTypes, setOf("termine", "vorlage", "abend", "modus", "wie", "notiz"))
                val modeText = readText(obj, "modus", name)
                val mode = if (modeText.isBlank()) DateMode.Add
                else DateMode.of(modeText) ?: throw Invalid("$name: „modus“ ist „$modeText“. Erlaubt: ergaenzen, ersetzen.")
                val likeText = readText(obj, "wie", name).lowercase()
                val like = if (likeText.isBlank()) null
                else DayKeys[likeText] ?: throw Invalid("$name: „wie“ ist „$likeText“. Erlaubt: ${DayKeys.keys.joinToString(", ")}.")
                if (like != null && mode == DateMode.Replace) throw Invalid("$name: „wie“ geht nur mit „modus“ ergaenzen, nicht mit ersetzen.")
                DateEntry(key, from, to, day, mode, like, readText(obj, "notiz", name))
            }
            else -> throw Invalid("$name: muss eine Liste von Terminen [ … ] oder ein Objekt { … } sein.")
        }
    }.sortedWith(compareBy({ it.from }, { it.to }))
    list.forEachIndexed { i, a ->
        list.drop(i + 1).firstOrNull { b -> a.overlaps(b) && !a.nestedIn(b) && !b.nestedIn(a) }?.let { b ->
            throw Invalid("Daten: „${a.key}“ und „${b.key}“ überschneiden sich. Erlaubt ist nur ein Eintrag, der ganz in einem längeren liegt (dann gilt der kürzere).")
        }
    }
    return list
}

/** Datum als „2026-12-17“ oder „17.12.2026“; sonst null. */
fun parseDate(text: String): LocalDate? {
    val t = text.trim()
    Regex("""(\d{4})-(\d{1,2})-(\d{1,2})""").matchEntire(t)?.let { m ->
        return runCatching { LocalDate.of(m.groupValues[1].toInt(), m.groupValues[2].toInt(), m.groupValues[3].toInt()) }.getOrNull()
    }
    Regex("""(\d{1,2})\.(\d{1,2})\.(\d{4})""").matchEntire(t)?.let { m ->
        return runCatching { LocalDate.of(m.groupValues[3].toInt(), m.groupValues[2].toInt(), m.groupValues[1].toInt()) }.getOrNull()
    }
    return null
}

/** Schlüssel unter „daten“: ein Datum oder ein Zeitraum „A bis B“ (auch „A/B“). */
private fun parseDateKey(key: String): Pair<LocalDate, LocalDate> {
    val parts = key.split(Regex("""\s+bis\s+|\s*/\s*""")).map { it.trim() }
    if (parts.size !in 1..2 || parts.any { it.isEmpty() }) throw Invalid("Daten: „$key“ ist kein Datum. Erwartet: \"2026-12-17\" oder \"2026-12-21 bis 2027-01-06\".")
    val dates = parts.map { parseDate(it) ?: throw Invalid("Daten: „$key“: „$it“ ist kein gültiges Datum (z. B. \"2026-12-17\" oder \"17.12.2026\").") }
    val from = dates.first()
    val to = dates.last()
    if (to.isBefore(from)) throw Invalid("Daten: „$key“: das Ende liegt vor dem Anfang.")
    if (ChronoUnit.DAYS.between(from, to) >= MAX_DATE_SPAN_DAYS) throw Invalid("Daten: „$key“ ist länger als $MAX_DATE_SPAN_DAYS Tage.")
    return from to to
}

/**
 * Neue Datei [incoming] (schon geprüft) mit dem gespeicherten Text [stored] zusammenführen:
 * „wochenplan“ in der Datei ersetzt Wochentage und „zeitraum“; ohne bleiben die bisherigen (ein „zeitraum“ allein ersetzt nur ihn).
 * „daten“ kommen zu den bisherigen dazu; bisherige Einträge mit demselben Zeitraum oder einer unerlaubten Überschneidung
 * fallen weg, ebenso (alte wie neue) Einträge, die vor mehr als [KEEP_PAST_DATES_DAYS] Tagen endeten.
 */
fun mergeWeekJson(stored: String?, incoming: String, today: LocalDate): String {
    val inc = JSONObject(incoming.trim().removePrefix("\uFEFF"))
    val old = stored?.let { runCatching { JSONObject(it) }.getOrNull() }
    val out = JSONObject()
    val weekSource = if (inc.has("wochenplan") || old == null) inc else old
    weekSource.opt("wochenplan")?.takeIf { it != JSONObject.NULL }?.let { out.put("wochenplan", it) }
    (if (inc.has("zeitraum") || inc.has("wochenplan")) inc else old)?.opt("zeitraum")?.takeIf { it != JSONObject.NULL }?.let { out.put("zeitraum", it) }
    val newDates = inc.optJSONObject("daten") ?: JSONObject()
    val newRanges = newDates.keys().asSequence().map { k -> parseDateKey(k).let { (f, t) -> DateEntry(k, f, t) } }.toList()
    val dates = JSONObject()
    old?.optJSONObject("daten")?.let { od ->
        od.keys().forEach { key ->
            val (f, t) = runCatching { parseDateKey(key) }.getOrNull() ?: return@forEach
            val e = DateEntry(key, f, t)
            val expired = t.isBefore(today.minusDays(KEEP_PAST_DATES_DAYS.toLong()))
            val replaced = newRanges.any { n -> n.overlaps(e) && !n.nestedIn(e) && !e.nestedIn(n) }
            if (!expired && !replaced) dates.put(key, od.get(key))
        }
    }
    newRanges.filter { !it.to.isBefore(today.minusDays(KEEP_PAST_DATES_DAYS.toLong())) }.forEach { dates.put(it.key, newDates.get(it.key)) }
    if (dates.length() > 0) out.put("daten", dates)
    val weekVersion = (weekSource.opt("version") as? Int) ?: WEEK_FORMAT_VERSION
    out.put("version", if (out.has("daten") || out.has("zeitraum") || !out.has("wochenplan")) WEEK_FORMAT_VERSION else weekVersion)
    return out.toString()
}

/** Gespeicherten Text ohne den Eintrag [key] unter „daten“; null = nichts mehr übrig. */
fun removeDateJson(stored: String, key: String): String? {
    val o = JSONObject(stored)
    o.optJSONObject("daten")?.let { it.remove(key); if (it.length() == 0) o.remove("daten") }
    return o.takeIf { it.has("wochenplan") || it.has("daten") }?.toString()
}

/** Gespeicherten Text ohne alle Einträge unter „daten“; null = nichts mehr übrig. */
fun removeAllDatesJson(stored: String): String? {
    val o = JSONObject(stored)
    o.remove("daten")
    return o.takeIf { it.has("wochenplan") }?.toString()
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

/** „abend“: { "ab": "19:00", "standard": "zuhause", "varianten": { "zuhause": [ … ], "mensa": [ … ] } }. */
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

/** Vorlage = Tagesplan wie im Editor: Blöcke mit Startzeit, jeder läuft bis zum nächsten (auch über Mitternacht). */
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

/** Plan für ein Datum: Vorlage des Tages (sonst [base], Abend nach [choice]) mit den Terminen darüber. Ohne Wochenplan = [base]. */
fun WeekPlan?.planFor(base: List<PlanBlock>, date: LocalDate, choice: String? = null): List<PlanBlock> {
    val d = this?.dayOn(date) ?: return base
    return planForDay(d.templateFor(base, choice), d.entries)
}

/** Vorlage für ein Datum ohne Termine (Datum vor Wochentag, sonst [base], Abend nach [choice]); danach richtet sich der Wecker. */
fun WeekPlan?.templateOn(base: List<PlanBlock>, date: LocalDate, choice: String? = null): List<PlanBlock> =
    this?.dayOn(date)?.templateFor(base, choice) ?: base

/** Vorlage des Tages (sonst [base]); mit Abend-Wahl ersetzen ab „ab“ die Blöcke der gewählten Variante alle Blöcke von dort an. */
fun WeekDay.templateFor(base: List<PlanBlock>, choice: String?): List<PlanBlock> {
    val t = template ?: base
    val e = evening ?: return t
    return (t.filter { minuteOf(it.start) < e.fromMin } + e.variants.getValue(e.pick(choice))).sortedBy { it.start }
}

/** Abend-Wahl, die an [date] um [now] noch offen ist (vor „ab“); null = keine Auswahl anzeigen. */
fun WeekPlan?.openEvening(date: LocalDate, now: LocalTime): Evening? =
    this?.dayOn(date)?.evening?.takeIf { minuteOf(now) < it.fromMin }

/** Nächste Frage „Wo isst du heute?“: [EVENING_ASK_MINUTES] vor „ab“, nur an Tagen mit Abend-Wahl und noch ohne Wahl. */
fun nextEveningAsk(week: WeekPlan?, now: LocalDateTime, chosen: (LocalDate) -> Boolean): Pair<LocalDateTime, LocalDate>? = week?.let {
    (0L..7L).map { now.toLocalDate().plusDays(it) }.firstNotNullOfOrNull { date ->
        val e = week.dayOn(date)?.evening ?: return@firstNotNullOfOrNull null
        val at = date.atStartOfDay().plusMinutes((e.fromMin - EVENING_ASK_MINUTES).toLong())
        (at to date).takeIf { at.isAfter(now) && !chosen(date) }
    }
}

/** Frage zur Abend-Wahl so viele Minuten vor „ab“. */
const val EVENING_ASK_MINUTES = 30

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
 * nur an dem Tag, dessen Vorlage (Wochentag oder Datum) den Block hat. Der letzte Block endet am Folgetag beim ersten.
 */
fun nextBlockAlarm(
    week: WeekPlan?,
    now: LocalDateTime,
    base: List<PlanBlock> = emptyList(),
    choiceOn: (LocalDate) -> String? = { null },
): LocalDateTime? = week?.let {
    (-1L..7L).flatMap { offset ->
        val date = now.toLocalDate().plusDays(offset)
        // Mit Abend-Wahl zählen die Blöcke der gewählten Variante dieses Tages.
        val blocks = week.dayOn(date)?.templateFor(base, choiceOn(date)).orEmpty()
        blocks.indices.filter { blocks[it].alarm }.map { i ->
            val end = blocks[(i + 1) % blocks.size].start
            date.atTime(end).let { if (end <= blocks[i].start) it.plusDays(1) else it }
        }
    }.filter { it.isAfter(now) }.minOrNull()
}

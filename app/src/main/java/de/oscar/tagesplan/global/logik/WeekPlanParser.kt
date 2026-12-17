/*
 * Liest die Wochenplan-JSON-Datei und meldet Fehler.
 */
package de.oscar.tagesplan.global.logik

import java.time.temporal.ChronoUnit
import java.time.LocalDate
import de.oscar.tagesplan.global.logik.WeekRules.dateLabel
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
     * @property hasWeek die Datei hatte Wochentage („wochenplan“)
     * @property newDates so viele Einträge unter „daten“ hatte sie
     */
    data class Ok(val week: WeekPlan, val hasWeek: Boolean = true, val newDates: Int = 0) : WeekImport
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
    /** Aktuelle Format-Version. Version 1 (typ frei, ohne Vorlage) und 2 (ohne „daten“) werden weiter gelesen. */
    const val WEEK_FORMAT_VERSION = 3

    /** Längster Zeitraum eines Eintrags unter „daten“ (Tage). */
    const val MAX_DATE_SPAN_DAYS = 366

    /** Schlüssel der Wochentage im JSON; Reihenfolge = Wochenreihenfolge */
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
        readWeek(text)
    } catch (e: Invalid) {
        WeekImport.Error(e.message.orEmpty())
    } catch (e: Exception) {
        WeekImport.Error("Die Datei ist kein gültiges JSON. Bitte Klammern, Kommas und Anführungszeichen prüfen.")
    }

    /**
     * Prüft die Datei und baut den Wochenplan.
     *
     * @param text Text
     * @return Wochenplan samt Angaben zur Datei
     */
    private fun readWeek(text: String): WeekImport.Ok {
        if (text.isBlank()) throw Invalid("Die Datei ist leer.")
        val root = runCatching { JSONObject(text.trim().removePrefix("\uFEFF")) }.getOrNull()
            ?: throw Invalid("Die Datei ist kein gültiges JSON-Objekt. Sie muss mit { beginnen.")
        val version = root.opt("version") ?: throw Invalid("Feld „version“ fehlt (erwartet: $WEEK_FORMAT_VERSION).")
        if (version != 1 && version != 2 && version != 3) throw Invalid("Unbekannte Version „$version“. Diese App kennt Version 1 bis $WEEK_FORMAT_VERSION.")
        val strictTypes = version != 1
        if (version == 3) {
            root.keys().forEach { k ->
                // „aufgaben“ liest TaskImportRules (eigene Aufgaben), hier nur erlaubt.
                if (k !in setOf("version", "wochenplan", "zeitraum", "daten", "aufgaben")) throw Invalid("Unbekanntes Feld „$k“. Erlaubt: version, wochenplan, zeitraum, daten, aufgaben.")
            }
            if (!root.has("wochenplan") && !root.has("daten")) throw Invalid("Weder „wochenplan“ noch „daten“ vorhanden.")
        } else {
            listOf("daten", "zeitraum").firstOrNull { root.has(it) }?.let { throw Invalid("„$it“ gibt es erst ab Version 3. Bitte \"version\": 3 eintragen.") }
        }
        val hasWeek = root.has("wochenplan") && root.opt("wochenplan") != JSONObject.NULL
        val days = if (!hasWeek && version == 3) emptyMap() else readWeekdays(root, strictTypes)
        val (validFrom, validTo) = readPeriod(root.opt("zeitraum"))
        val dates = readDates(root.opt("daten"), strictTypes)
        return WeekImport.Ok(WeekPlan(days, dates, validFrom, validTo), hasWeek = hasWeek, newDates = dates.size)
    }

    /**
     * Liest „wochenplan“.
     *
     * @param root Wurzel der Datei
     * @param strictTypes true = Termin-Art ist Pflicht
     * @return alle sieben Wochentage
     */
    private fun readWeekdays(root: JSONObject, strictTypes: Boolean): Map<DayOfWeek, WeekDay> {
        val week = root.opt("wochenplan") as? JSONObject ?: throw Invalid("Feld „wochenplan“ fehlt oder ist kein Objekt.")
        week.keys().forEach { key ->
            if (key !in DayKeys) throw Invalid("Unbekannter Tag „$key“. Erlaubt: ${DayKeys.keys.joinToString(", ")}.")
        }
        return DayKeys.entries.associate { (key, day) ->
            val name = dayName(day)
            day to when (val raw = week.opt(key)) {
                null, JSONObject.NULL -> WeekDay() // fehlender Tag = leerer Tag
                is JSONArray -> WeekDay(readEntries(raw, name, strictTypes))
                is JSONObject -> readDay(raw, name, strictTypes, setOf("termine", "vorlage", "abend"))
                else -> throw Invalid("$name: „$key“ muss eine Liste [ … ] oder ein Objekt { \"termine\": …, \"vorlage\": … } sein.")
            }
        }
    }

    /**
     * Tag in Objekt-Form: Termine, Vorlage, Abend.
     *
     * @param raw Objekt aus der Datei
     * @param name Name des Tages für Fehlermeldungen
     * @param strictTypes true = Termin-Art ist Pflicht
     * @param allowed erlaubte Felder (bei Daten mehr, die liest der Aufrufer)
     * @return Tag
     */
    private fun readDay(raw: JSONObject, name: String, strictTypes: Boolean, allowed: Set<String>): WeekDay {
        raw.keys().forEach { k -> if (k !in allowed) throw Invalid("$name: unbekanntes Feld „$k“. Erlaubt: ${allowed.joinToString(", ")}.") }
        return WeekDay(
            entries = readEntries(listOrEmpty(raw, "termine", name), name, strictTypes),
            template = raw.opt("vorlage")?.takeIf { it != JSONObject.NULL }?.let {
                readTemplate(it as? JSONArray ?: throw Invalid("$name: „vorlage“ muss eine Liste [ … ] sein."), "$name, Vorlage") { i -> "$name, Vorlage-Block $i" }
            },
            evening = raw.opt("abend")?.takeIf { it != JSONObject.NULL }?.let {
                readEvening(it as? JSONObject ?: throw Invalid("$name: „abend“ muss ein Objekt { … } sein."), name)
            },
        )
    }

    /**
     * „zeitraum“: { "von": "2026-09-14", "bis": "2026-12-23" }, beide optional.
     *
     * @param raw Feld aus der Datei
     * @return erster und letzter Tag
     */
    private fun readPeriod(raw: Any?): Pair<LocalDate?, LocalDate?> {
        if (raw == null || raw == JSONObject.NULL) return null to null
        val o = raw as? JSONObject ?: throw Invalid("„zeitraum“ muss ein Objekt { \"von\": …, \"bis\": … } sein.")
        o.keys().forEach { k -> if (k !in setOf("von", "bis")) throw Invalid("Zeitraum: unbekanntes Feld „$k“. Erlaubt: von, bis.") }
        /**
         * Liest eine Grenze.
         *
         * @param field Feldname
         * @return Datum oder null
         */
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

    /**
     * „daten“: { "2026-12-17": …, "2026-12-21 bis 2027-01-06": … }.
     *
     * @param raw Feld aus der Datei
     * @param strictTypes true = Termin-Art ist Pflicht
     * @return Einträge nach Beginn sortiert
     */
    private fun readDates(raw: Any?, strictTypes: Boolean): List<DateEntry> {
        if (raw == null || raw == JSONObject.NULL) return emptyList()
        val o = raw as? JSONObject ?: throw Invalid("„daten“ muss ein Objekt { \"2026-12-17\": … } sein.")
        val list = o.keys().asSequence().toList().map { key -> readDate(key, o.opt(key), strictTypes) }
            .sortedWith(compareBy({ it.from }, { it.to }))
        list.forEachIndexed { i, a ->
            list.drop(i + 1).firstOrNull { b -> a.overlaps(b) && !a.nestedIn(b) && !b.nestedIn(a) }?.let { b ->
                throw Invalid("Daten: „${a.key}“ und „${b.key}“ überschneiden sich. Erlaubt ist nur ein Eintrag, der ganz in einem längeren liegt (dann gilt der kürzere).")
            }
        }
        return list
    }

    /**
     * Ein Eintrag unter „daten“.
     *
     * @param key Datum oder Zeitraum
     * @param v Liste von Terminen oder Objekt
     * @param strictTypes true = Termin-Art ist Pflicht
     * @return Eintrag
     */
    private fun readDate(key: String, v: Any?, strictTypes: Boolean): DateEntry {
        val (from, to) = parseDateKey(key)
        val name = dateLabel(from, to)
        return when (v) {
            is JSONArray -> DateEntry(key, from, to, WeekDay(readEntries(v, name, strictTypes)))
            is JSONObject -> {
                val day = readDay(v, name, strictTypes, setOf("termine", "vorlage", "abend", "modus", "wie", "notiz"))
                val modeText = readText(v, "modus", name)
                val mode = if (modeText.isBlank()) DateMode.Add
                else DateMode.of(modeText) ?: throw Invalid("$name: „modus“ ist „$modeText“. Erlaubt: ergaenzen, ersetzen.")
                val likeText = readText(v, "wie", name).lowercase()
                val like = if (likeText.isBlank()) null
                else DayKeys[likeText] ?: throw Invalid("$name: „wie“ ist „$likeText“. Erlaubt: ${DayKeys.keys.joinToString(", ")}.")
                if (like != null && mode == DateMode.Replace) throw Invalid("$name: „wie“ geht nur mit „modus“ ergaenzen, nicht mit ersetzen.")
                DateEntry(key, from, to, day, mode, like, readText(v, "notiz", name))
            }
            else -> throw Invalid("$name: muss eine Liste von Terminen [ … ] oder ein Objekt { … } sein.")
        }
    }

    /**
     * Datum als „2026-12-17“ oder „17.12.2026“.
     *
     * @param text Text
     * @return Datum oder null
     */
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

    /**
     * Schlüssel unter „daten“: ein Datum oder ein Zeitraum „A bis B“ (auch „A/B“).
     *
     * @param key Schlüssel
     * @return erster und letzter Tag
     */
    internal fun parseDateKey(key: String): Pair<LocalDate, LocalDate> {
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

/*
 * Modell des Wochenplans und Regeln für den heutigen Tag.
 *
 * Wochenplan-Import (Format in docs/wochenplan-format.md). Jeder Wochentag hat eigene Termine; sie werden über den
 * Tagesplan des Tages gelegt. Hat der Tag eine eigene Vorlage, ist sie der Tagesplan dieses Tages (statt des normalen).
 * Ein leerer Tag zeigt den normalen Tagesplan. Nichts Persönliches im Code.
 */
package de.oscar.tagesplan.global.logik

import java.time.temporal.ChronoUnit
import java.time.format.DateTimeFormatter
import androidx.compose.ui.graphics.Color
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import de.oscar.tagesplan.global.logik.PlanEditing.timeOf
import de.oscar.tagesplan.global.ui.theme.BlockColors
import java.time.DayOfWeek
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.LocalTime

/**
 * Ein Termin: [fromMin] bis [toMin] in Minuten seit Mitternacht (toMin bis 1440 = 24:00).
 *
 * @property fromMin Beginn in Minuten seit Mitternacht
 * @property toMin Ende in Minuten seit Mitternacht
 * @property title Titel
 * @property place Ort
 * @property type Art des Termins
 */
data class WeekEntry(val fromMin: Int, val toMin: Int, val title: String, val place: String = "", val type: String = "")

/**
 * Ein Wochentag: Termine (nach Beginn sortiert, ohne Überschneidung), optional ein eigener Tagesplan und eine Abend-Wahl.
 *
 * @property entries Termine des Tages
 * @property template Vorlage
 * @property evening Abend-Wahl des Tages
 */
data class WeekDay(val entries: List<WeekEntry> = emptyList(), val template: List<PlanBlock>? = null, val evening: Evening? = null)

/**
 * Abend-Wahl eines Tages (Feld „abend“): ab [fromMin] gelten statt der Vorlage-Blöcke die Blöcke der gewählten Variante.
 * Namen und Blöcke kommen komplett aus der Datei; [default] gilt ohne Wahl.
 *
 * @property fromMin Beginn in Minuten seit Mitternacht
 * @property default Standardwert
 * @property variants Blöcke je Variante
 */
data class Evening(val fromMin: Int, val default: String, val variants: Map<String, List<PlanBlock>>) {
    /**
     * Gültige Wahl, sonst [default].
     *
     * @param choice gewählte Variante
     * @return Name der Variante
     */
    fun pick(choice: String?): String = choice?.takeIf { it in variants } ?: default
}

/**
 * Wie ein Eintrag unter „daten“ mit dem Wochentag umgeht.
 *
 * @property key Wert in der Datei
 */
enum class DateMode(val key: String) {
    /** Termine kommen zum Wochentag dazu (überschneidende Termine des Wochentags fallen weg), Vorlage/Abend ersetzen nur, wenn angegeben. */
    Add("ergaenzen"),
    /** Der Wochentag gilt an diesem Datum nicht; nur was der Eintrag selbst hat (leer = normaler Tagesplan). */
    Replace("ersetzen");

    /** Zugriff über den Wert aus der Datei. */
    companion object {
        /**
         * Sucht den Modus zu einem Wert; „ergänzen“ geht auch mit Umlaut.
         *
         * @param key Wert aus der Datei
         * @return Modus oder null
         */
        fun of(key: String) = entries.firstOrNull { it.key == key.trim().lowercase().replace("ä", "ae") }
    }
}

/**
 * Eintrag unter „daten“: gilt von [from] bis [to] (ein einzelner Tag: beide gleich).
 *
 * @property key Schlüssel aus der Datei
 * @property from erster Tag
 * @property to letzter Tag
 * @property day Termine, Vorlage und Abend-Wahl des Eintrags
 * @property mode ergänzen oder ersetzen
 * @property like statt des eigenen Wochentags gilt dieser (z. B. Feiertag wie Sonntag)
 * @property note Notiz für den Kalender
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
    /** Länge in Tagen, 0 = ein Tag. */
    val span: Long get() = ChronoUnit.DAYS.between(from, to)

    /**
     * Ob der Eintrag an einem Datum gilt.
     *
     * @param date Datum
     * @return true, wenn im Zeitraum
     */
    fun covers(date: LocalDate) = !date.isBefore(from) && !date.isAfter(to)

    /**
     * Ob sich zwei Einträge überschneiden.
     *
     * @param o anderer Eintrag
     * @return true bei gemeinsamen Tagen
     */
    fun overlaps(o: DateEntry) = !to.isBefore(o.from) && !o.to.isBefore(from)

    /**
     * Ob dieser Eintrag ganz in [o] liegt und kürzer ist: dann gilt er vor [o].
     *
     * @param o längerer Eintrag
     * @return true, wenn verschachtelt
     */
    fun nestedIn(o: DateEntry) = span < o.span && !from.isBefore(o.from) && !to.isAfter(o.to)
}

/**
 * Wochenplan: Wochentage, dazu einzelne Daten. Ein Datum geht dem Wochentag vor; liegen zwei Einträge übereinander,
 * gilt der kürzere.
 *
 * @property days je Wochentag
 * @property dates Einträge unter „daten“
 * @property validFrom Wochentage gelten erst ab hier (null = immer)
 * @property validTo Wochentage gelten bis hier (null = immer)
 */
data class WeekPlan(
    val days: Map<DayOfWeek, WeekDay> = emptyMap(),
    val dates: List<DateEntry> = emptyList(),
    val validFrom: LocalDate? = null,
    val validTo: LocalDate? = null,
) {
    /**
     * Ob die Wochentage an einem Datum gelten.
     *
     * @param date Datum
     * @return true im Gültigkeitszeitraum
     */
    fun inPeriod(date: LocalDate) = (validFrom == null || !date.isBefore(validFrom)) && (validTo == null || !date.isAfter(validTo))

    /**
     * Eintrag unter „daten“, der an einem Datum gilt (der kürzeste, falls mehrere).
     *
     * @param date Datum
     * @return Eintrag oder null
     */
    fun dateEntry(date: LocalDate): DateEntry? = dates.filter { it.covers(date) }.minByOrNull { it.span }

    /**
     * Was an einem Datum gilt: Datum vor Wochentag.
     *
     * @param date Datum
     * @return Tag, null = normaler Tagesplan ohne Termine
     */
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

/**
 * Feste Termin-Arten (ab Format-Version 2 Pflicht), jede mit eigener Farbe und Beschriftung.
 *
 * @property key Schlüssel
 * @property label Beschriftung
 * @property color Farbe
 */
enum class WeekType(val key: String, val label: String, val color: Color) {
    Uni("uni", "Uni", BlockColors.Blue),
    Pause("pause", "Pause", Color(0xFF8A93A3)),
    Mensa("mensa", "Mensa", BlockColors.Orange),
    Nachhilfe("nachhilfe", "Nachhilfe", BlockColors.Violet);

    /** Zugriff über den Schlüssel aus der Datei. */
    companion object {
        /**
         * Sucht die Termin-Art zu einem Schlüssel.
         *
         * @param key Schlüssel
         * @return Art oder null
         */
        fun of(key: String) = entries.firstOrNull { it.key.equals(key.trim(), ignoreCase = true) }
    }
}

/** Modell des Wochenplans und Regeln für den heutigen Tag. */
object WeekRules {
    /** Ausgeschriebene Wochentage für Meldungen */
    private val DayNames = mapOf(
        DayOfWeek.MONDAY to "Montag", DayOfWeek.TUESDAY to "Dienstag", DayOfWeek.WEDNESDAY to "Mittwoch",
        DayOfWeek.THURSDAY to "Donnerstag", DayOfWeek.FRIDAY to "Freitag", DayOfWeek.SATURDAY to "Samstag", DayOfWeek.SUNDAY to "Sonntag",
    )

    /** Frage zur Abend-Wahl so viele Minuten vor „ab“. */
    const val EVENING_ASK_MINUTES = 30

    /**
     * Anzeigename einer Variante: Schlüssel aus der Datei mit großem Anfangsbuchstaben („zuhause“ → „Zuhause“).
     *
     * @param key Schlüssel
     * @return Anzeigename
     */
    fun variantLabel(key: String) = key.replaceFirstChar { it.titlecase() }

    /**
     * Deutscher Name eines Wochentags.
     *
     * @param day betroffener Tag
     * @return Name
     */
    fun dayName(day: DayOfWeek): String = DayNames.getValue(day)

    /** Kurze Wochentage für die Liste kommender Daten */
    private val ShortDay = mapOf(
        DayOfWeek.MONDAY to "Mo", DayOfWeek.TUESDAY to "Di", DayOfWeek.WEDNESDAY to "Mi", DayOfWeek.THURSDAY to "Do",
        DayOfWeek.FRIDAY to "Fr", DayOfWeek.SATURDAY to "Sa", DayOfWeek.SUNDAY to "So",
    )
    /** Datum in deutscher Schreibweise */
    private val DateFmt = DateTimeFormatter.ofPattern("dd.MM.yyyy")

    /**
     * Datum oder Zeitraum als Text, z. B. „Do 17.12.2026“ oder „Mo 21.12.2026 – Mi 06.01.2027“.
     *
     * @param from erster Tag
     * @param to letzter Tag
     * @return Beschriftung
     */
    fun dateLabel(from: LocalDate, to: LocalDate = from): String {
        /**
         * Ein Datum mit Wochentagskürzel.
         *
         * @param d Datum
         * @return Text
         */
        fun one(d: LocalDate) = ShortDay.getValue(d.dayOfWeek) + " " + d.format(DateFmt)
        return if (from == to) one(from) else one(from) + " – " + one(to)
    }

    /**
     * Plan für ein Datum: Vorlage des Tages (sonst [base], Abend nach [choice]) mit den Terminen darüber. Ohne Wochenplan = [base].
     *
     * @param base normaler Tagesplan
     * @param date Datum
     * @param choice gewählte Variante
     * @return Blöcke des Tages
     */
    fun WeekPlan?.planFor(base: List<PlanBlock>, date: LocalDate, choice: String? = null): List<PlanBlock> {
        val d = this?.dayOn(date) ?: return base
        return planForDay(d.templateFor(base, choice), d.entries)
    }

    /**
     * Vorlage für ein Datum ohne Termine (Datum vor Wochentag, sonst [base], Abend nach [choice]); danach richtet sich der Wecker.
     *
     * @param base normaler Tagesplan
     * @param date Datum
     * @param choice gewählte Variante
     * @return Blöcke des Tages
     */
    fun WeekPlan?.templateOn(base: List<PlanBlock>, date: LocalDate, choice: String? = null): List<PlanBlock> =
        this?.dayOn(date)?.templateFor(base, choice) ?: base

    /**
     * Vorlage des Tages (sonst [base]); mit Abend-Wahl ersetzen ab „ab“ die Blöcke der gewählten Variante alle Blöcke von dort an.
     *
     * @param base normaler Tagesplan
     * @param choice gewählte Variante
     * @return Blöcke des Tages
     */
    fun WeekDay.templateFor(base: List<PlanBlock>, choice: String?): List<PlanBlock> {
        val t = template ?: base
        val e = evening ?: return t
        return (t.filter { minuteOf(it.start) < e.fromMin } + e.variants.getValue(e.pick(choice))).sortedBy { it.start }
    }

    /**
     * Abend-Wahl, die an [date] um [now] noch offen ist (vor „ab“); null = keine Auswahl anzeigen.
     *
     * @param date Datum
     * @param now aktueller Zeitpunkt
     * @return offene Abend-Wahl oder null
     */
    fun WeekPlan?.openEvening(date: LocalDate, now: LocalTime): Evening? =
        this?.dayOn(date)?.evening?.takeIf { minuteOf(now) < it.fromMin }

    /**
     * Nächste Frage „Wo isst du heute?“: [EVENING_ASK_MINUTES] vor „ab“, nur an Tagen mit Abend-Wahl und noch ohne Wahl.
     *
     * @param week Wochenplan
     * @param now aktueller Zeitpunkt
     * @param chosen sagt, ob für ein Datum schon gewählt wurde
     * @return Zeitpunkt und Datum oder null
     */
    fun nextEveningAsk(week: WeekPlan?, now: LocalDateTime, chosen: (LocalDate) -> Boolean): Pair<LocalDateTime, LocalDate>? = week?.let {
        (0L..7L).map { now.toLocalDate().plusDays(it) }.firstNotNullOfOrNull { date ->
            val e = week.dayOn(date)?.evening ?: return@firstNotNullOfOrNull null
            val at = date.atStartOfDay().plusMinutes((e.fromMin - EVENING_ASK_MINUTES).toLong())
            (at to date).takeIf { at.isAfter(now) && !chosen(date) }
        }
    }

    /**
     * Tagesplan für einen Tag: [entries] werden über [base] gelegt. Ein Termin ersetzt in seiner Zeit den Plan;
     * an seinem Ende geht der Block weiter, der dort ohnehin laufen würde. Ohne Termine bleibt [base] unverändert.
     * Fortsetzungen eines Blocks, der vorher schon zu sehen ist, bringen keine Punkte (sonst doppelt).
     *
     * @param base normaler Tagesplan
     * @param entries Termine des Tages
     * @return Blöcke inklusive Termine
     */
    fun planForDay(base: List<PlanBlock>, entries: List<WeekEntry>): List<PlanBlock> {
        if (entries.isEmpty() || base.isEmpty()) return base
        val blocks = base.sortedBy { it.start }
        /**
         * Ob ein Termin die Minute belegt.
         *
         * @param minute Minute seit Mitternacht
         * @return true, wenn belegt
         */
        fun covered(minute: Int) = entries.any { minute >= it.fromMin && minute < it.toMin }
        /**
         * Block, der zu einer Minute ohnehin dran wäre.
         *
         * @param minute Minute seit Mitternacht
         * @return Block
         */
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

    /**
     * Nächster Block-Wecker nach [now]: Ende (= Start des nächsten Blocks) jedes Vorlage-Blocks mit „wecker“,
     * nur an dem Tag, dessen Vorlage (Wochentag oder Datum) den Block hat. Der letzte Block endet am Folgetag beim ersten.
     *
     * @param week Wochenplan
     * @param now aktueller Zeitpunkt
     * @param base normaler Tagesplan
     * @param choiceOn liefert die Abend-Wahl eines Datums
     * @return Zeitpunkt oder null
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

    /**
     * Freie Typen (Version 1): gleicher Typ = gleiche Farbe, unabhängig von Groß-/Kleinschreibung.
     *
     * @param key Schlüssel
     * @return Farbe
     */
    private fun colorFor(key: String) = BlockColors.All[Math.floorMod(key.trim().lowercase().hashCode(), BlockColors.All.size)]
}

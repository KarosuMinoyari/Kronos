/*
 * Speichert die gezogenen Tagesquests (Regeln in global/logik/DailyQuests.kt). Was heute möglich ist, sammelt
 * app/DailyFacts.kt und gibt es hinein.
 */
package de.oscar.tagesplan.global.daten

import android.content.Context
import de.oscar.tagesplan.global.logik.DAILY_HISTORY_DAYS
import de.oscar.tagesplan.global.logik.DailyNeed
import de.oscar.tagesplan.global.logik.DailyQuest
import de.oscar.tagesplan.global.logik.DailyRules.dailyQuest
import de.oscar.tagesplan.global.logik.DailyRules.drawDaily
import de.oscar.tagesplan.global.logik.DailyRules.rerollDaily
import java.time.LocalDate

/**
 * Die Tagesquests eines Tages.
 *
 * @property date Datum
 * @property quests Quests in Zieh-Reihenfolge
 * @property rerolled ob schon getauscht wurde
 */
data class DailyDay(val date: LocalDate, val quests: List<DailyQuest>, val rerolled: Boolean)

/**
 * Tagesquests (SharedPreferences „daily“): beim ersten Öffnen des Tages gezogen, danach fest. Merkt sich die
 * Ziehungen der letzten [DAILY_HISTORY_DAYS] Tage gegen Wiederholungen und für die Sperrzeiten.
 *
 * @param context Android-Context
 */
class DailyStore(context: Context) {
    private val prefs = context.getSharedPreferences("daily", Context.MODE_PRIVATE)

    /**
     * Gezogene IDs je Tag.
     *
     * @return gezogene IDs je Tag
     */
    private fun drawn(): Map<LocalDate, List<String>> = prefs.getString("drawn", null).orEmpty().lines().mapNotNull { line ->
        val f = line.split('\t')
        runCatching { LocalDate.parse(f[0]) to f.drop(1).filter(String::isNotEmpty) }.getOrNull()
    }.toMap()

    /**
     * Speichert die Ziehungen und vergisst zu alte.
     *
     * @param map Ziehungen je Tag
     * @param today heutiges Datum, von dem aus gekürzt wird
     */
    private fun saveDrawn(map: Map<LocalDate, List<String>>, today: LocalDate) {
        val keep = map.filterKeys { !it.isBefore(today.minusDays(DAILY_HISTORY_DAYS.toLong())) }
        prefs.edit().putString("drawn", keep.entries.joinToString("\n") { (d, ids) -> (listOf(d.toString()) + ids).joinToString("\t") }).apply()
    }

    /**
     * Wann jede Quest zuletzt gezogen wurde (nur Tage vor [today]).
     *
     * @param today heutiges Datum
     * @return je Quest-ID der letzte Tag, an dem sie gezogen wurde
     */
    private fun last(today: LocalDate): Map<String, LocalDate> = buildMap {
        drawn().filterKeys { it.isBefore(today) }.toSortedMap().forEach { (d, ids) -> ids.forEach { put(it, d) } }
    }

    /**
     * Tagesquests von [today]; beim ersten Aufruf des Tages gezogen.
     *
     * @param today heutiges Datum
     * @param available was heute möglich ist
     * @return Quests des Tages
     */
    fun day(today: LocalDate, available: Set<DailyNeed>): DailyDay {
        val stored = drawn()[today]?.mapNotNull(::dailyQuest)?.map { it.on(available) }
        if (stored != null && stored.isNotEmpty()) return DailyDay(today, stored, prefs.getString("rerolled", null) == today.toString())
        val quests = drawDaily(today, available, last(today))
        saveDrawn(drawn() + (today to quests.map { it.id }), today)
        return DailyDay(today, quests, false)
    }

    /**
     * Einmal am Tag eine offene Quest tauschen.
     *
     * @param today heutiges Datum
     * @param available was heute möglich ist
     * @param index Platz der Quest
     * @return neuer Stand, null = schon getauscht oder keine andere da
     */
    fun reroll(today: LocalDate, available: Set<DailyNeed>, index: Int): DailyDay? {
        val current = day(today, available)
        if (current.rerolled) return null
        val next = rerollDaily(current.quests, index, today, available, last(today)) ?: return null
        saveDrawn(drawn() + (today to next.map { it.id }), today)
        prefs.edit().putString("rerolled", today.toString()).apply()
        return DailyDay(today, next, true)
    }
}

package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.Quest
import java.time.LocalDate
import kotlin.random.Random

/*
 * Zufällige Tagesquests (seit 1.46.0): jeden Tag [DAILY_PER_TIER] je Stufe aus dem Pool, gezogen mit dem Datum als Saat
 * (Neustart ändert nichts), nur was heute möglich ist, keine Wiederholung innerhalb von [DAILY_NO_REPEAT_DAYS] Tagen.
 * Einmal am Tag tauschen. Alle erledigt: [DAILY_ALL_BONUS]. Manche zählt die App selbst ([DailyCheck]).
 */

enum class DailyTier(val label: String, val xp: Int) { Easy("Leicht", 15), Medium("Mittel", 25), Hard("Schwer", 40) }

/** Was eine Quest voraussetzt; ohne das wird sie nicht gezogen. */
enum class DailyNeed { Alarm, Kitchen, Blocks, Tasks, Long }

/** Wie eine Quest erledigt wird: von Hand oder automatisch aus dem, was die App über den Tag weiß ([DayFacts]). */
enum class DailyCheck { Manual, Breakfast, AllMeals, Cooked, OnTime, Sleep, OneBlock, AllBlocks, OneTask, TwoTasks, ThreeTasks, OwnBudgetFull, LongStep }

data class DailyQuest(
    val key: String,
    val title: String,
    val tier: DailyTier,
    val check: DailyCheck = DailyCheck.Manual,
    val hint: String? = null,
    val needs: Set<DailyNeed> = emptySet(),
) {
    val id: String get() = "daily:$key"
    val auto: Boolean get() = check != DailyCheck.Manual
    val quest: Quest get() = Quest(id, title, tier.xp, hint ?: if (auto) "zählt automatisch" else null, XpKind.Daily)
}

const val DAILY_PER_TIER = 2
const val DAILY_ALL_BONUS = 30
const val DAILY_NO_REPEAT_DAYS = 3
const val DAILY_BONUS_ID = "daily:bonus"

private val AK = setOf(DailyNeed.Kitchen)
private val AA = setOf(DailyNeed.Alarm)
private val AB = setOf(DailyNeed.Blocks)
private val AT = setOf(DailyNeed.Tasks)

/** Pool der Tagesquests. Schlüssel nie ändern (gespeichert); die früheren Extra-Quests behalten ihren Namen. */
val DailyPool: List<DailyQuest> = listOf(
    // Leicht
    DailyQuest("pushups", "20 Liegestütze", DailyTier.Easy),
    DailyQuest("cold", "Kalt duschen", DailyTier.Easy),
    DailyQuest("water", "2 Liter trinken", DailyTier.Easy),
    DailyQuest("stretch", "10 Minuten dehnen", DailyTier.Easy),
    DailyQuest("desk", "Schreibtisch aufräumen", DailyTier.Easy),
    DailyQuest("message", "Jemandem schreiben, von dem du lange nichts gehört hast", DailyTier.Easy),
    DailyQuest("nophone", "Erste 30 Minuten nach dem Aufstehen ohne Handy", DailyTier.Easy),
    DailyQuest("breakfast", "Frühstück eintragen", DailyTier.Easy, DailyCheck.Breakfast, needs = AK),
    DailyQuest("task1", "Eine eigene Aufgabe erledigen", DailyTier.Easy, DailyCheck.OneTask, needs = AT),
    DailyQuest("block1", "Einen Block mit XP abhaken", DailyTier.Easy, DailyCheck.OneBlock, needs = AB),
    // Mittel
    DailyQuest("walk", "Spaziergang", DailyTier.Medium, hint = "mindestens 30 Minuten"),
    DailyQuest("read", "Ein Kapitel lesen", DailyTier.Medium),
    DailyQuest("tidy", "Zimmer aufräumen", DailyTier.Medium),
    DailyQuest("focus", "30 Minuten lernen, Handy in einem anderen Raum", DailyTier.Medium),
    DailyQuest("laundry", "Wäsche machen", DailyTier.Medium),
    DailyQuest("meals", "Alle drei Mahlzeiten eintragen", DailyTier.Medium, DailyCheck.AllMeals, needs = AK),
    DailyQuest("cook", "Selbst kochen", DailyTier.Medium, DailyCheck.Cooked, needs = AK),
    DailyQuest("ontime", "Pünktlich aufstehen", DailyTier.Medium, DailyCheck.OnTime, hint = "bis $WAKE_FULL_MINUTES Minuten nach dem Wecker", needs = AA),
    DailyQuest("task2", "Zwei eigene Aufgaben erledigen", DailyTier.Medium, DailyCheck.TwoTasks, needs = AT),
    DailyQuest("longstep", "Einen Schritt bei einer längeren Aufgabe", DailyTier.Medium, DailyCheck.LongStep, needs = setOf(DailyNeed.Long)),
    // Schwer
    DailyQuest("gym", "Ins Gym gehen", DailyTier.Hard),
    DailyQuest("sport", "30 Minuten Sport", DailyTier.Hard),
    DailyQuest("deep", "2 Stunden konzentriert arbeiten", DailyTier.Hard),
    DailyQuest("screenfree", "Abends eine Stunde vor dem Schlafen kein Bildschirm", DailyTier.Hard),
    DailyQuest("bigtidy", "Eine Ecke gründlich aufräumen oder putzen", DailyTier.Hard),
    DailyQuest("sleep", "Höchstens 10 Minuten Bildschirm in der Nacht", DailyTier.Hard, DailyCheck.Sleep, needs = AA),
    DailyQuest("allblocks", "Alle Blöcke mit XP abhaken", DailyTier.Hard, DailyCheck.AllBlocks, needs = AB),
    DailyQuest("task3", "Drei eigene Aufgaben erledigen", DailyTier.Hard, DailyCheck.ThreeTasks, needs = AT),
    DailyQuest("budget", "Tagesbudget eigener Aufgaben voll machen", DailyTier.Hard, DailyCheck.OwnBudgetFull, hint = "$OWN_DAILY_BUDGET XP", needs = AT),
)

fun dailyQuest(id: String): DailyQuest? = DailyPool.firstOrNull { it.id == id }

/** Saat je Tag und Stufe (gleich auf jedem Gerät-Neustart; [salt] für den Tausch). */
private fun rng(date: LocalDate, salt: Int) = Random(date.toEpochDay() * 7919 + salt)

private fun candidates(tier: DailyTier, available: Set<DailyNeed>, pool: List<DailyQuest>) =
    pool.filter { it.tier == tier && available.containsAll(it.needs) }

/**
 * Tagesquests für [date]: je Stufe [DAILY_PER_TIER], bevorzugt keine aus [recent] (letzte Tage). Reicht das nicht,
 * dürfen auch kürzlich gezogene wieder kommen. Reihenfolge: Leicht, Mittel, Schwer.
 */
fun drawDaily(date: LocalDate, available: Set<DailyNeed>, recent: Set<String> = emptySet(), pool: List<DailyQuest> = DailyPool): List<DailyQuest> =
    DailyTier.entries.flatMap { tier ->
        val all = candidates(tier, available, pool).shuffled(rng(date, tier.ordinal))
        (all.filter { it.id !in recent } + all.filter { it.id in recent }).take(DAILY_PER_TIER)
    }

/** Eine Quest tauschen: andere derselben Stufe, nicht schon heute gezogen, bevorzugt nicht aus [recent]; null = keine da. */
fun rerollDaily(current: List<DailyQuest>, index: Int, date: LocalDate, available: Set<DailyNeed>, recent: Set<String> = emptySet(), pool: List<DailyQuest> = DailyPool): List<DailyQuest>? {
    val old = current.getOrNull(index) ?: return null
    val others = candidates(old.tier, available, pool).filter { c -> current.none { it.id == c.id } }.shuffled(rng(date, 100 + index))
    val pick = others.firstOrNull { it.id !in recent } ?: others.firstOrNull() ?: return null
    return current.toMutableList().also { it[index] = pick }
}

/** Was die App über den Tag weiß, für die automatischen Tagesquests. null = nicht erfasst. */
data class DayFacts(
    val breakfast: Boolean = false,
    val meals: Int = 0,
    val cooked: Boolean = false,
    val minutesLate: Long? = null,
    val sleepScreenMinutes: Long? = null,
    val blocksDone: Int = 0,
    val blocksTotal: Int = 0,
    val tasksDone: Int = 0,
    val ownXp: Int = 0,
    val longStepToday: Boolean = false,
)

fun DailyCheck.met(f: DayFacts): Boolean = when (this) {
    DailyCheck.Manual -> false
    DailyCheck.Breakfast -> f.breakfast
    DailyCheck.AllMeals -> f.meals >= 3
    DailyCheck.Cooked -> f.cooked
    DailyCheck.OnTime -> f.minutesLate?.let { it <= WAKE_FULL_MINUTES } == true
    DailyCheck.Sleep -> f.sleepScreenMinutes?.let { it <= 10 } == true
    DailyCheck.OneBlock -> f.blocksDone >= 1
    DailyCheck.AllBlocks -> f.blocksTotal > 0 && f.blocksDone >= f.blocksTotal
    DailyCheck.OneTask -> f.tasksDone >= 1
    DailyCheck.TwoTasks -> f.tasksDone >= 2
    DailyCheck.ThreeTasks -> f.tasksDone >= 3
    DailyCheck.OwnBudgetFull -> f.ownXp >= OWN_DAILY_BUDGET
    DailyCheck.LongStep -> f.longStepToday
}

private val bonusQuest = Quest(DAILY_BONUS_ID, "Alle Tagesquests", DAILY_ALL_BONUS, kind = XpKind.Daily)

/**
 * Automatische Tagesquests und Bonus an den Tagesstand anpassen: erfüllt und offen → gutschreiben, nicht mehr erfüllt
 * (z. B. Mahlzeit zurückgenommen) → zurücknehmen. Von Hand abgehakte bleiben, wie sie sind.
 */
fun syncDaily(state: QuestState, today: LocalDate, daily: List<DailyQuest>, facts: DayFacts): QuestState {
    var s = state
    daily.filter { it.auto }.forEach { q ->
        val done = q.id in s.doneOn(today)
        val met = q.check.met(facts)
        if (met && !done) s = s.pay(q.quest, today)
        if (!met && done) s = s.unpay(q.quest, today)
    }
    val all = daily.isNotEmpty() && daily.all { it.id in s.doneOn(today) }
    val bonus = DAILY_BONUS_ID in s.doneOn(today)
    if (all && !bonus) s = s.pay(bonusQuest, today)
    if (!all && bonus) s = s.unpay(bonusQuest, today)
    return s
}

/** Tagesquests, die im Tages-Rating als erledigte Quest zählen (ohne Bonus; vor 1.46.0 die Extra-Quests). */
fun countsAsQuest(id: String) = (id.startsWith("daily:") && id != DAILY_BONUS_ID) || id in de.oscar.tagesplan.data.LegacyExtraQuestIds

/*
 * Zufällige Tagesquests: jeden Tag [DAILY_PER_TIER] je Stufe aus [DailyPool], gezogen mit dem Datum als Saat (ein
 * Neustart ändert nichts), nur was heute möglich ist, bevorzugt nichts aus den letzten [DAILY_NO_REPEAT_DAYS] Tagen.
 * Am Tag kommen möglichst verschiedene [DailyCategory]. Seltene Quests haben eine Sperrzeit, je Gruppe kommt höchstens eine am Tag. Manche zählt die App selbst
 * ([DailyCheck]). Gespeichert vom DailyStore, die Tagesfakten sammelt app/DailyFacts.kt, XP laufen über [QuestState].
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.LegacyExtraQuestIds
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_FULL_MINUTES
import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.random.Random

/**
 * Stufe einer Tagesquest.
 *
 * @property label Anzeigename
 * @property xp XP beim Abschluss
 */
enum class DailyTier(val label: String, val xp: Int) { Easy("Leicht", 15), Medium("Mittel", 25), Hard("Schwer", 40) }

/**
 * Kategorie einer Tagesquest: wirkt nur auf die Ziehung (möglichst verschiedene am Tag) und die Anzeige, nicht auf
 * die gespeicherten Daten.
 *
 * @property label Anzeigename
 */
enum class DailyCategory(val label: String) {
    Sport("Sport & Gesundheit"), Home("Haushalt"), Learning("Lernen"), Social("Soziales"), Other("Sonstiges")
}

/** Was eine Quest voraussetzt; ohne das wird sie nicht gezogen: Wecker, Küche, Blöcke mit XP, eigene bzw. längere Aufgaben. */
enum class DailyNeed { Alarm, Kitchen, Blocks, Tasks, Long }

/** Wie eine Quest erledigt wird: von Hand oder automatisch aus den [DayFacts]. */
enum class DailyCheck { Manual, Breakfast, AllMeals, Cooked, OnTime, Sleep, OneBlock, AllBlocks, OneTask, TwoTasks, ThreeTasks, OwnBudgetFull, LongStep }

/**
 * Eine Tagesquest.
 *
 * @property key Schlüssel (gespeichert, nie ändern)
 * @property title Titel
 * @property tier Stufe
 * @property check wie sie erledigt wird
 * @property hint kurzer Hinweis
 * @property needs ohne das wird sie nicht gezogen
 * @property autoNeeds nur damit zählt sie automatisch, sonst von Hand („Selbst kochen“ ohne Küche)
 * @property cooldown frühestens nach so vielen Tagen wieder (0 = nur die weiche Regel)
 * @property group höchstens eine Quest je Gruppe am Tag
 * @property category Kategorie (Anzeige, Ziehung mischt sie)
 * @property retired wird nie mehr gezogen, bleibt für gespeicherte IDs
 */
data class DailyQuest(
    val key: String,
    val title: String,
    val tier: DailyTier,
    val check: DailyCheck = DailyCheck.Manual,
    val hint: String? = null,
    val needs: Set<DailyNeed> = emptySet(),
    val autoNeeds: Set<DailyNeed> = emptySet(),
    val cooldown: Int = 0,
    val group: String? = null,
    val retired: Boolean = false,
    val category: DailyCategory = DailyCategory.Other,
) {
    /** ID der Quest im Punktestand. */
    val id: String get() = "daily:$key"

    /** Ob die App sie selbst zählt (dann nicht antippbar). */
    val auto: Boolean get() = check != DailyCheck.Manual

    /** Als Quest mit XP ihrer Stufe. */
    val quest: Quest get() = Quest(id, title, tier.xp, hint, XpKind.Daily)

    /**
     * So, wie sie heute gilt: fehlt etwas aus [autoNeeds], wird sie von Hand abgehakt.
     *
     * @param available was heute möglich ist
     * @return Quest für heute
     */
    fun on(available: Set<DailyNeed>): DailyQuest = if (auto && !available.containsAll(autoNeeds)) copy(check = DailyCheck.Manual) else this
}

/** Quests je Stufe und Tag. */
const val DAILY_PER_TIER = 2

/** XP (und Punkte), wenn alle Tagesquests erledigt sind. */
const val DAILY_ALL_BONUS = 30

/** So viele Tage lang wird eine gezogene Quest möglichst nicht wiederholt. */
const val DAILY_NO_REPEAT_DAYS = 3

/** ID des Bonus im Punktestand. */
const val DAILY_BONUS_ID = "daily:bonus"

/**
 * Was die App über den Tag weiß, für die automatischen Tagesquests; null = nicht erfasst.
 *
 * @property breakfast Frühstück abgehakt
 * @property meals abgehakte Mahlzeiten
 * @property cooked selbst gekocht
 * @property minutesLate Minuten nach der Weckzeit aufgestanden
 * @property sleepScreenMinutes Bildschirmminuten in der Nacht
 * @property blocksDone abgehakte Blöcke
 * @property blocksTotal Blöcke mit XP
 * @property tasksDone erledigte eigene Tagesaufgaben
 * @property ownXp heute verbrauchtes Tagesbudget
 * @property longStepToday heute ein Schritt bei einer längeren Aufgabe
 */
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

/** Quest braucht die Küche */
private val AK = setOf(DailyNeed.Kitchen)
/** Quest braucht den Wecker */
private val AA = setOf(DailyNeed.Alarm)
/** Quest braucht Blöcke mit Punkten */
private val AB = setOf(DailyNeed.Blocks)
/** Quest braucht eigene Aufgaben */
private val AT = setOf(DailyNeed.Tasks)

// Gruppen: höchstens eine davon am Tag.
private const val G_RUN = "run"
/** Gruppe Liegestütze: aus einer Gruppe kommt höchstens eine Quest am Tag */
private const val G_PUSH = "pushups"
/** Gruppe Lesen */
private const val G_READ = "read"
/** Gruppe Aufräumen */
private const val G_TIDY = "tidy"
/** Gruppe draußen */
private const val G_OUT = "outside"
/** Gruppe Kontakt zu Menschen */
private const val G_SOCIAL = "social"
/** Gruppe Handy */
private const val G_PHONE = "phone"
/** Gruppe Mahlzeiten */
private const val G_MEALS = "meals"
/** Gruppe eigene Aufgaben */
private const val G_TASKS = "tasks"
/** Gruppe Lernen: höchstens eine Lernquest am Tag */
private const val G_STUDY = "study"
/** Gruppe Tagesplan-Blöcke */
private const val G_BLOCKS = "blocks"

/**
 * Pool der Tagesquests. Schlüssel nie ändern (gespeichert); die früheren Extra-Quests behalten ihren Namen.
 * Nicht mehr gewollte Quests nicht löschen, sondern [DailyQuest.retired] setzen.
 */
val DailyPool: List<DailyQuest> = listOf(
    // Leicht
    DailyQuest("pushups", "20 Liegestütze", DailyTier.Easy, group = G_PUSH, category = DailyCategory.Sport),
    DailyQuest("cold", "Kalt duschen", DailyTier.Easy, category = DailyCategory.Sport),
    DailyQuest("water", "2 Liter trinken", DailyTier.Easy, category = DailyCategory.Sport),
    DailyQuest("stretch", "10 Minuten dehnen", DailyTier.Easy, category = DailyCategory.Sport),
    DailyQuest("desk", "Schreibtisch aufräumen", DailyTier.Easy, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("message", "Jemandem schreiben, von dem du lange nichts gehört hast", DailyTier.Easy, cooldown = 7, group = G_SOCIAL, category = DailyCategory.Social),
    DailyQuest("nophone", "Erste 30 Minuten nach dem Aufstehen ohne Handy", DailyTier.Easy, category = DailyCategory.Other),
    DailyQuest("plank", "1 Minute Plank", DailyTier.Easy, category = DailyCategory.Sport),
    DailyQuest("air", "10 Minuten an die frische Luft", DailyTier.Easy, group = G_OUT, category = DailyCategory.Sport),
    DailyQuest("breathe", "5 Minuten meditieren oder bewusst atmen", DailyTier.Easy, category = DailyCategory.Sport),
    DailyQuest("bed", "Bett machen", DailyTier.Easy, category = DailyCategory.Home),
    DailyQuest("veggies", "Zwei Portionen Obst oder Gemüse essen", DailyTier.Easy, category = DailyCategory.Sport),
    DailyQuest("grateful", "Drei Dinge aufschreiben, für die du dankbar bist", DailyTier.Easy, cooldown = 3, category = DailyCategory.Other),
    DailyQuest("top3", "Die drei wichtigsten Dinge für morgen aufschreiben", DailyTier.Easy, category = DailyCategory.Other),
    DailyQuest("kind", "Etwas Nettes für jemanden tun", DailyTier.Easy, cooldown = 5, category = DailyCategory.Social),
    DailyQuest("pages", "10 Seiten lesen", DailyTier.Easy, group = G_READ, category = DailyCategory.Learning),
    DailyQuest("breakfast", "Frühstück eintragen", DailyTier.Easy, DailyCheck.Breakfast, needs = AK, group = G_MEALS, category = DailyCategory.Sport),
    DailyQuest("task1", "Eine eigene Aufgabe erledigen", DailyTier.Easy, DailyCheck.OneTask, needs = AT, group = G_TASKS, category = DailyCategory.Other),
    DailyQuest("block1", "Einen Block mit XP abhaken", DailyTier.Easy, DailyCheck.OneBlock, needs = AB, group = G_BLOCKS, category = DailyCategory.Other),
    // Mittel
    DailyQuest("walk", "Spaziergang", DailyTier.Medium, hint = "mindestens 30 Minuten", group = G_OUT, category = DailyCategory.Sport),
    DailyQuest("run3", "3 km laufen", DailyTier.Medium, group = G_RUN, category = DailyCategory.Sport),
    DailyQuest("read", "Ein Kapitel lesen", DailyTier.Medium, group = G_READ, category = DailyCategory.Learning),
    DailyQuest("tidy", "Zimmer aufräumen", DailyTier.Medium, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("focus", "30 Minuten lernen, Handy in einem anderen Raum", DailyTier.Medium, category = DailyCategory.Learning),
    DailyQuest("squats", "50 Kniebeugen", DailyTier.Medium, category = DailyCategory.Sport),
    DailyQuest("learn", "20 Minuten etwas Neues lernen", DailyTier.Medium, hint = "Sprache, Instrument, Skill …", category = DailyCategory.Learning),
    DailyQuest("dishes", "Abwasch machen und Küche aufräumen", DailyTier.Medium, category = DailyCategory.Home),
    DailyQuest("journal", "10 Minuten Tagebuch schreiben", DailyTier.Medium, category = DailyCategory.Other),
    DailyQuest("phone1h", "Eine Stunde bewusst ohne Handy", DailyTier.Medium, group = G_PHONE, category = DailyCategory.Other),
    DailyQuest("call", "Jemanden anrufen, mit dem du länger nicht geredet hast", DailyTier.Medium, cooldown = 7, group = G_SOCIAL, category = DailyCategory.Social),
    DailyQuest("digital", "Digital aufräumen", DailyTier.Medium, hint = "Mails, Downloads oder Fotos", cooldown = 7, category = DailyCategory.Home),
    DailyQuest("sheets", "Bett frisch beziehen", DailyTier.Medium, cooldown = 14, category = DailyCategory.Home),
    DailyQuest("laundry", "Wäsche machen", DailyTier.Medium, retired = true, category = DailyCategory.Home),
    DailyQuest("cook", "Selbst kochen", DailyTier.Medium, DailyCheck.Cooked, autoNeeds = AK, group = G_MEALS, category = DailyCategory.Sport),
    DailyQuest("meals", "Alle drei Mahlzeiten eintragen", DailyTier.Medium, DailyCheck.AllMeals, needs = AK, group = G_MEALS, category = DailyCategory.Sport),
    DailyQuest("ontime", "Pünktlich aufstehen", DailyTier.Medium, DailyCheck.OnTime, hint = "bis $WAKE_FULL_MINUTES Minuten nach dem Wecker", needs = AA, category = DailyCategory.Sport),
    DailyQuest("task2", "Zwei eigene Aufgaben erledigen", DailyTier.Medium, DailyCheck.TwoTasks, needs = AT, group = G_TASKS, category = DailyCategory.Other),
    DailyQuest("longstep", "Einen Schritt bei einer längeren Aufgabe", DailyTier.Medium, DailyCheck.LongStep, needs = setOf(DailyNeed.Long), category = DailyCategory.Other),
    // Schwer
    DailyQuest("gym", "Ins Gym gehen", DailyTier.Hard, retired = true, category = DailyCategory.Sport),
    DailyQuest("sport", "30 Minuten Sport", DailyTier.Hard, hint = "auch ohne Geräte: Workout zu Hause, Rad, Laufen", category = DailyCategory.Sport),
    DailyQuest("run5", "5 km laufen", DailyTier.Hard, group = G_RUN, category = DailyCategory.Sport),
    DailyQuest("push100", "100 Liegestütze", DailyTier.Hard, hint = "über den Tag verteilt", group = G_PUSH, category = DailyCategory.Sport),
    DailyQuest("steps", "10.000 Schritte", DailyTier.Hard, hint = "Schrittzähler des Handys", category = DailyCategory.Sport),
    DailyQuest("deep", "2 Stunden konzentriert arbeiten", DailyTier.Hard, category = DailyCategory.Learning),
    DailyQuest("screenfree", "Abends eine Stunde vor dem Schlafen kein Bildschirm", DailyTier.Hard, category = DailyCategory.Sport),
    DailyQuest("bigtidy", "Eine Ecke gründlich aufräumen oder putzen", DailyTier.Hard, cooldown = 5, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("dreaded", "Die Sache erledigen, die du schon länger aufschiebst", DailyTier.Hard, cooldown = 3, category = DailyCategory.Other),
    DailyQuest("nosocial", "Ganzer Tag ohne Social Media", DailyTier.Hard, cooldown = 5, category = DailyCategory.Other),
    DailyQuest("phone3h", "3 Stunden am Stück ohne Handy", DailyTier.Hard, group = G_PHONE, category = DailyCategory.Other),
    DailyQuest("nosugar", "Ganzer Tag ohne Süßigkeiten und Süßgetränke", DailyTier.Hard, category = DailyCategory.Sport),
    DailyQuest("sleep", "Höchstens 10 Minuten Bildschirm in der Nacht", DailyTier.Hard, DailyCheck.Sleep, needs = AA, category = DailyCategory.Sport),
    DailyQuest("allblocks", "Alle Blöcke mit XP abhaken", DailyTier.Hard, DailyCheck.AllBlocks, needs = AB, group = G_BLOCKS, category = DailyCategory.Other),
    DailyQuest("task3", "Drei eigene Aufgaben erledigen", DailyTier.Hard, DailyCheck.ThreeTasks, needs = AT, group = G_TASKS, category = DailyCategory.Other),
    DailyQuest("budget", "Tagesbudget eigener Aufgaben voll machen", DailyTier.Hard, DailyCheck.OwnBudgetFull, hint = "$OWN_DAILY_BUDGET XP", needs = AT, group = G_TASKS, category = DailyCategory.Other),
    // Neu seit 1.56.0 (Kategorien): Sport und Gesundheit
    DailyQuest("stairs", "Treppe statt Lift oder Rolltreppe", DailyTier.Easy, category = DailyCategory.Sport),
    DailyQuest("eyes", "Alle 20 Minuten 20 Sekunden in die Ferne schauen", DailyTier.Easy, hint = "20-20-20 gegen müde Augen beim Bildschirm", category = DailyCategory.Sport),
    DailyQuest("bike", "30 Minuten Velo fahren", DailyTier.Medium, group = G_OUT, category = DailyCategory.Sport),
    DailyQuest("yoga", "20 Minuten Yoga oder Mobility", DailyTier.Medium, category = DailyCategory.Sport),
    DailyQuest("hiit", "15 Minuten Intervalltraining", DailyTier.Medium, category = DailyCategory.Sport),
    DailyQuest("train60", "60 Minuten Training", DailyTier.Hard, hint = "Gym, Schwimmen, Team- oder Ausdauersport", category = DailyCategory.Sport),
    DailyQuest("hike", "Eine Stunde und mehr draussen wandern", DailyTier.Hard, group = G_OUT, category = DailyCategory.Sport),
    // Haushalt
    DailyQuest("trash", "Müll, Altglas und Papier wegbringen", DailyTier.Easy, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("wipe", "Küche und Tisch abwischen", DailyTier.Easy, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("clothes", "Alle Kleider vom Stuhl und Boden versorgen", DailyTier.Easy, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("bathroom", "Bad putzen", DailyTier.Medium, cooldown = 5, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("vacuum", "Staubsaugen oder Boden wischen", DailyTier.Medium, cooldown = 3, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("fridge", "Kühlschrank ausmisten", DailyTier.Medium, cooldown = 7, category = DailyCategory.Home),
    DailyQuest("wash", "Wäsche waschen und versorgen", DailyTier.Medium, cooldown = 3, category = DailyCategory.Home),
    DailyQuest("wardrobe", "Kleiderschrank ausmisten", DailyTier.Hard, cooldown = 14, group = G_TIDY, category = DailyCategory.Home),
    DailyQuest("mealprep", "Essen für mehrere Tage vorkochen", DailyTier.Hard, cooldown = 5, category = DailyCategory.Home),
    // Lernen
    DailyQuest("vocab", "10 Minuten Vokabeln oder Karteikarten", DailyTier.Easy, group = G_STUDY, category = DailyCategory.Learning),
    DailyQuest("summary", "Die heutige Vorlesung in fünf Sätzen zusammenfassen", DailyTier.Easy, group = G_STUDY, category = DailyCategory.Learning),
    DailyQuest("exercise", "Eine Übungsaufgabe selbst lösen", DailyTier.Medium, group = G_STUDY, category = DailyCategory.Learning),
    DailyQuest("skim", "Das Skript für die nächste Vorlesung überfliegen", DailyTier.Medium, group = G_STUDY, category = DailyCategory.Learning),
    DailyQuest("code", "30 Minuten programmieren oder an einem eigenen Projekt arbeiten", DailyTier.Medium, group = G_STUDY, category = DailyCategory.Learning),
    DailyQuest("exam", "Eine Altprüfung unter Zeitdruck bearbeiten", DailyTier.Hard, cooldown = 3, group = G_STUDY, category = DailyCategory.Learning),
    DailyQuest("pomodoro", "Vier Lernblöcke zu 25 Minuten", DailyTier.Hard, hint = "5 Minuten Pause dazwischen", group = G_STUDY, category = DailyCategory.Learning),
    // Soziales
    DailyQuest("thanks", "Dich bei jemandem bedanken", DailyTier.Easy, group = G_SOCIAL, category = DailyCategory.Social),
    DailyQuest("compliment", "Jemandem ein ehrliches Kompliment machen", DailyTier.Easy, cooldown = 3, group = G_SOCIAL, category = DailyCategory.Social),
    DailyQuest("lunch", "Mit jemandem zusammen essen", DailyTier.Medium, group = G_SOCIAL, category = DailyCategory.Social),
    DailyQuest("help", "Einem Kommilitonen bei etwas helfen", DailyTier.Medium, cooldown = 3, group = G_SOCIAL, category = DailyCategory.Social),
    DailyQuest("family", "Familie anrufen", DailyTier.Medium, cooldown = 5, group = G_SOCIAL, category = DailyCategory.Social),
    DailyQuest("meetup", "Etwas mit Freunden unternehmen", DailyTier.Hard, cooldown = 4, group = G_SOCIAL, category = DailyCategory.Social),
    DailyQuest("newperson", "Mit jemand Neuem ein Gespräch anfangen", DailyTier.Hard, cooldown = 7, group = G_SOCIAL, category = DailyCategory.Social),
    // Sonstiges
    DailyQuest("money", "Ausgaben von heute eintragen", DailyTier.Easy, category = DailyCategory.Other),
    DailyQuest("mail", "Eine liegen gebliebene Mail beantworten", DailyTier.Easy, category = DailyCategory.Other),
    DailyQuest("admin", "Eine Erledigung abhaken: Formular, Rechnung oder Termin", DailyTier.Medium, cooldown = 3, category = DailyCategory.Other),
    DailyQuest("hobby", "30 Minuten für ein Hobby", DailyTier.Medium, category = DailyCategory.Other),
    DailyQuest("automate", "Etwas automatisieren, das du sonst von Hand machst", DailyTier.Hard, cooldown = 7, category = DailyCategory.Other),
    DailyQuest("firsttime", "Etwas zum ersten Mal ausprobieren", DailyTier.Hard, cooldown = 7, category = DailyCategory.Other),
)

/** So viele Tage müssen die Ziehungen gespeichert bleiben (weiche Regel und längste Sperrzeit). */
val DAILY_HISTORY_DAYS: Int = maxOf(DAILY_NO_REPEAT_DAYS, DailyPool.maxOf { it.cooldown })

/** Ziehen, Tauschen, automatisches Abhaken. */
object DailyRules {
    /** Zeile des Bonus als Quest. */
    private val bonusQuest = Quest(DAILY_BONUS_ID, "Alle Tagesquests", DAILY_ALL_BONUS, kind = XpKind.Daily)

    /**
     * Quest zu einer gespeicherten ID.
     *
     * @param id ID
     * @return Quest, null = unbekannt
     */
    fun dailyQuest(id: String): DailyQuest? = DailyPool.firstOrNull { it.id == id }

    /**
     * Saat je Tag und Stufe: gleich nach jedem Neustart; [salt] unterscheidet Stufen und Tausch.
     *
     * @param date Tag
     * @param salt Zusatz je Stufe bzw. Tausch
     * @return Zufallsgenerator
     */
    private fun rng(date: LocalDate, salt: Int) = Random(date.toEpochDay() * 7919 + salt)

    /**
     * Quests einer Stufe, die gezogen werden dürfen.
     *
     * @param tier Stufe
     * @param available erfüllte Voraussetzungen
     * @param pool alle Quests
     * @return passende Quests
     */
    private fun candidates(tier: DailyTier, available: Set<DailyNeed>, pool: List<DailyQuest>) =
        pool.filter { it.tier == tier && !it.retired && available.containsAll(it.needs) }

    /**
     * 0 = frisch, 1 = in den letzten [DAILY_NO_REPEAT_DAYS] Tagen gezogen, 2 = noch in der Sperrzeit.
     *
     * @param q Quest
     * @param date Tag der Ziehung
     * @param last letzter Ziehungstag je ID
     * @return 0, 1 oder 2
     */
    private fun staleness(q: DailyQuest, date: LocalDate, last: Map<String, LocalDate>): Int {
        val ago = last[q.id]?.let { ChronoUnit.DAYS.between(it, date) } ?: return 0
        return when {
            ago < q.cooldown -> 2
            ago <= DAILY_NO_REPEAT_DAYS -> 1
            else -> 0
        }
    }

    /**
     * Nächste Quest aus der gemischten Liste: nie doppelt, Gruppe noch frei, frische zuerst, dann die Kategorie, die am Tag am seltensten ist, zur Not auch in der
     * Sperrzeit. Reicht der Pool wegen der Gruppen nicht, zählt die Gruppe nicht.
     *
     * @param ordered gemischte Kandidaten
     * @param taken schon gezogene
     * @param date Tag der Ziehung
     * @param last letzter Ziehungstag je ID
     * @return Quest, null = keine mehr
     */
    private fun pick(ordered: List<DailyQuest>, taken: List<DailyQuest>, date: LocalDate, last: Map<String, LocalDate>): DailyQuest? {
        val unused = ordered.filter { c -> taken.none { it.id == c.id } }
        val free = unused.filter { c -> c.group == null || taken.none { it.group == c.group } }.ifEmpty { unused }
        return free.minByOrNull { staleness(it, date, last) * 100 + taken.count { t -> t.category == it.category } }
    }

    /**
     * Tagesquests eines Tages, Reihenfolge Leicht, Mittel, Schwer.
     *
     * @param date Datum
     * @param available was heute möglich ist
     * @param last wann eine Quest zuletzt gezogen wurde (Tage davor)
     * @param pool Auswahl
     * @return Quests, schon für [available] angepasst
     */
    fun drawDaily(date: LocalDate, available: Set<DailyNeed>, last: Map<String, LocalDate> = emptyMap(), pool: List<DailyQuest> = DailyPool): List<DailyQuest> {
        val picked = mutableListOf<DailyQuest>()
        DailyTier.entries.forEach { tier ->
            val all = candidates(tier, available, pool).shuffled(rng(date, tier.ordinal))
            repeat(DAILY_PER_TIER) { pick(all, picked, date, last)?.let(picked::add) }
        }
        return picked.map { it.on(available) }
    }

    /**
     * Eine Quest tauschen: andere derselben Stufe, nicht schon heute gezogen, Gruppe frei, bevorzugt frisch.
     *
     * @param current Quests des Tages
     * @param index Platz der zu tauschenden
     * @param date Datum
     * @param available was heute möglich ist
     * @param last wann eine Quest zuletzt gezogen wurde
     * @param pool Auswahl
     * @return neue Liste, null = keine andere da
     */
    fun rerollDaily(current: List<DailyQuest>, index: Int, date: LocalDate, available: Set<DailyNeed>, last: Map<String, LocalDate> = emptyMap(), pool: List<DailyQuest> = DailyPool): List<DailyQuest>? {
        val old = current.getOrNull(index) ?: return null
        val others = current.filterIndexed { i, _ -> i != index }
        val options = candidates(old.tier, available, pool).filter { it.id != old.id }.shuffled(rng(date, 100 + index))
        val choice = pick(options, others, date, last) ?: return null
        return current.toMutableList().also { it[index] = choice.on(available) }
    }

    /**
     * Ob eine automatische Bedingung erfüllt ist.
     *
     * @param check Bedingung
     * @param f Tagesfakten
     * @return true, wenn erfüllt
     */
    fun met(check: DailyCheck, f: DayFacts): Boolean = when (check) {
        DailyCheck.Manual -> false
        DailyCheck.Breakfast -> f.breakfast
        DailyCheck.AllMeals -> f.meals >= Meal.entries.size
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

    /**
     * Automatische Quests und Bonus an den Tagesstand anpassen: erfüllt und offen → gutschreiben, nicht mehr erfüllt
     * (z. B. Mahlzeit zurückgenommen) → zurücknehmen. Von Hand abgehakte bleiben.
     *
     * @param state Punktestand
     * @param today heutiges Datum
     * @param daily Quests des Tages
     * @param facts Tagesfakten
     * @return neuer Stand
     */
    fun syncDaily(state: QuestState, today: LocalDate, daily: List<DailyQuest>, facts: DayFacts): QuestState {
        var s = state
        daily.filter { it.auto }.forEach { q ->
            val done = q.id in s.doneOn(today)
            val met = met(q.check, facts)
            if (met && !done) s = s.pay(q.quest, today)
            if (!met && done) s = s.unpay(q.quest, today)
        }
        val all = daily.isNotEmpty() && daily.all { it.id in s.doneOn(today) }
        val bonus = DAILY_BONUS_ID in s.doneOn(today)
        if (all && !bonus) s = s.pay(bonusQuest, today)
        if (!all && bonus) s = s.unpay(bonusQuest, today)
        return s
    }

    /**
     * Ob eine erledigte ID im Tages-Rating als Quest zählt (Tagesquests ohne Bonus und die früheren Extra-Quests).
     *
     * @param id ID
     * @return true, wenn ja
     */
    fun countsAsQuest(id: String) = (id.startsWith("daily:") && id != DAILY_BONUS_ID) || id in LegacyExtraQuestIds
}

/*
 * Essensfenster und Maße des Essens-Schiebers.
 *
 * Mahlzeiten (seit 1.36.0): Fenster um die Essens-Blöcke, Zutatenpreise, Kosten, Kassenbon von Hand. */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import java.time.LocalTime

/**
 * Die drei Seiten der Küche.
 *
 * @property label Beschriftung
 */
enum class KitchenPage(val label: String) { Overview("Übersicht"), Recipes("Rezepte"), Pantry("Vorrat") }

/** Essensfenster und Maße des Essens-Schiebers. */
object MealTimes {
    /** Beginn von Mittag bzw. Abend für Blöcke, die nur „Essen“ oder „Kochen“ heißen. */
    private const val LUNCH_FROM_MIN = 10 * 60 + 30

    /** Ein Block „Essen“ oder „Kochen“ ab 15:30 gilt als Abendessen */
    private const val DINNER_FROM_MIN = 15 * 60 + 30

    /** Block ohne Mahlzeit im Namen; welche es ist, entscheidet die Uhrzeit */
    private val PlainMeal = Regex("\\b(essen|kochen)\\b")

    /** Höhe der Bahn und Durchmesser des Knopfs (dp). */
    const val SLIDE_HEIGHT_DP = 116

    /** Größe des Schieber-Knopfs */
    const val SLIDE_KNOB_DP = 44

    /** Ab diesem Anteil des Wegs zum Rand zählt die Wahl. */
    const val SLIDE_COMMIT = 0.92f

    /** Aufleuchten und Übergang ins Wort. */
    const val SLIDE_GLOW_MS = 480

    /**
     * Welche Mahlzeit ein Block ist, sonst null.
     *
     * @param block Block des Tagesplans
     * @return Mahlzeit oder null
     */
    fun mealOf(block: PlanBlock): Meal? {
        val t = block.title.lowercase()
        return when {
            "frühstück" in t -> Meal.Breakfast
            "mittag" in t || "mensa" in t -> Meal.Lunch
            "abendessen" in t || "abendbrot" in t -> Meal.Dinner
            PlainMeal.containsMatchIn(t) -> minuteOf(block.start).let {
                if (it < LUNCH_FROM_MIN) Meal.Breakfast else if (it < DINNER_FROM_MIN) Meal.Lunch else Meal.Dinner
            }
            else -> null
        }
    }

    /**
     * Essens-Block der Mahlzeit im Tagesplan und seine Länge (bis zum nächsten Block).
     *
     * @param plan Blöcke des Tagesplans
     * @param meal Mahlzeit
     * @return Block und Länge oder null
     */
    fun mealBlock(plan: List<PlanBlock>, meal: Meal): Pair<PlanBlock, Int>? {
        val sorted = plan.sortedBy { it.start }
        val i = sorted.indexOfFirst { mealOf(it) == meal }
        if (i < 0) return null
        return sorted[i] to Math.floorMod(minuteOf(sorted[(i + 1) % sorted.size].start) - minuteOf(sorted[i].start), DAY_MINUTES)
    }

    /**
     * Ist der Knopf der Mahlzeit bei [now] aktiv? Von [Meal.padMinutes] vor bis so lange nach dem Essens-Block;
     * ohne Block im Plan um die Uhrzeit des To-do-Eintrags ([fallback]).
     *
     * @param plan Blöcke des Tagesplans
     * @param meal Mahlzeit
     * @param fallback Ersatzwert
     * @param now aktueller Zeitpunkt
     * @return true, wenn der Knopf aktiv ist
     */
    fun mealOpen(plan: List<PlanBlock>, meal: Meal, fallback: LocalTime?, now: LocalTime): Boolean {
        val (from, to) = mealWindow(plan, meal, fallback) ?: return false
        return Math.floorMod(minuteOf(now) - minuteOf(from), DAY_MINUTES) <= Math.floorMod(minuteOf(to) - minuteOf(from), DAY_MINUTES)
    }

    /**
     * Zeitfenster der Mahlzeit (von, bis); ohne Essens-Block um [fallback], ohne beides null.
     *
     * @param plan Blöcke des Tagesplans
     * @param meal Mahlzeit
     * @param fallback Ersatzwert
     * @return Beginn und Ende oder null
     */
    fun mealWindow(plan: List<PlanBlock>, meal: Meal, fallback: LocalTime?): Pair<LocalTime, LocalTime>? {
        val block = mealBlock(plan, meal)
        val start = block?.first?.start ?: fallback ?: return null
        return start.minusMinutes(meal.padMinutes.toLong()) to start.plusMinutes(((block?.second ?: 0) + meal.padMinutes).toLong())
    }

    /**
     * Wahl beim Loslassen bei [pos] (-1 oberer Rand, 1 unterer): false = selber kochen, true = auswärts, null = zurück.
     *
     * @param pos Lage des Knopfs (-1 oben bis 1 unten)
     * @return true = auswärts, false = kochen, null = zurückfedern
     */
    fun slideChoice(pos: Float): Boolean? = if (pos <= -SLIDE_COMMIT) false else if (pos >= SLIDE_COMMIT) true else null
}

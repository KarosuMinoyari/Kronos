package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.BreakfastId
import de.oscar.tagesplan.data.PlanBlock
import java.time.LocalDate
import java.time.LocalTime
import java.time.YearMonth

/* Mahlzeiten (seit 1.36.0): Fenster um die Essens-Blöcke, Zutatenpreise, Kosten, Kassenbon von Hand. */

/** [todoId] = bisheriger To-do-Eintrag (gleicher Haken, gleiche Punkte, Frühstück beendet den Wecker). */
enum class Meal(val todoId: String, val title: String, val short: String, val padMinutes: Int) {
    Breakfast(BreakfastId, "Frühstück", "Früh", 15),
    Lunch("lunch", "Mittagessen", "Mittag", 30),
    Dinner("dinner", "Abendessen", "Abend", 30),
}

/** Beginn von Mittag bzw. Abend für Blöcke, die nur „Essen“ oder „Kochen“ heißen. */
private const val LUNCH_FROM_MIN = 10 * 60 + 30
private const val DINNER_FROM_MIN = 15 * 60 + 30
private val PlainMeal = Regex("\\b(essen|kochen)\\b")

/** Welche Mahlzeit ein Block ist, sonst null. */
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

/** Essens-Block der Mahlzeit im Tagesplan und seine Länge (bis zum nächsten Block). */
fun mealBlock(plan: List<PlanBlock>, meal: Meal): Pair<PlanBlock, Int>? {
    val sorted = plan.sortedBy { it.start }
    val i = sorted.indexOfFirst { mealOf(it) == meal }
    if (i < 0) return null
    return sorted[i] to Math.floorMod(minuteOf(sorted[(i + 1) % sorted.size].start) - minuteOf(sorted[i].start), DAY_MINUTES)
}

/**
 * Ist der Knopf der Mahlzeit bei [now] aktiv? Von [Meal.padMinutes] vor bis so lange nach dem Essens-Block;
 * ohne Block im Plan um die Uhrzeit des To-do-Eintrags ([fallback]).
 */
fun mealOpen(plan: List<PlanBlock>, meal: Meal, fallback: LocalTime?, now: LocalTime): Boolean {
    val (from, to) = mealWindow(plan, meal, fallback) ?: return false
    return Math.floorMod(minuteOf(now) - minuteOf(from), DAY_MINUTES) <= Math.floorMod(minuteOf(to) - minuteOf(from), DAY_MINUTES)
}

/** Zeitfenster der Mahlzeit (von, bis); ohne Essens-Block um [fallback], ohne beides null. */
fun mealWindow(plan: List<PlanBlock>, meal: Meal, fallback: LocalTime?): Pair<LocalTime, LocalTime>? {
    val block = mealBlock(plan, meal)
    val start = block?.first?.start ?: fallback ?: return null
    return start.minusMinutes(meal.padMinutes.toLong()) to start.plusMinutes(((block?.second ?: 0) + meal.padMinutes).toLong())
}

// ---- Schieber ----

/** Höhe der Bahn und Durchmesser des Knopfs (dp). */
const val SLIDE_HEIGHT_DP = 116
const val SLIDE_KNOB_DP = 44
/** Ab diesem Anteil des Wegs zum Rand zählt die Wahl. */
const val SLIDE_COMMIT = 0.92f
/** Aufleuchten und Übergang ins Wort. */
const val SLIDE_GLOW_MS = 480

/** Wahl beim Loslassen bei [pos] (-1 oberer Rand, 1 unterer): false = selber kochen, true = auswärts, null = zurück. */
fun slideChoice(pos: Float): Boolean? = if (pos <= -SLIDE_COMMIT) false else if (pos >= SLIDE_COMMIT) true else null

// ---- Preise ----

/** Grundeinheit und Faktor: kg→g, l→ml, alles andere bleibt (auch ohne Einheit). */
private fun baseUnit(unit: String): Pair<String, Double> = when (unit.lowercase()) {
    "kg" -> "g" to 1000.0
    "l" -> "ml" to 1000.0
    else -> unit.lowercase() to 1.0
}

fun priceKey(name: String, unit: String) = name.trim().lowercase() + "|" + baseUnit(unit).first

/** Cent je Grundeinheit aus einem Einkauf (ohne Menge = ein Stück). */
fun unitPrice(item: Ingredient, cents: Int): Double = cents / ((item.amount?.takeIf { it > 0 } ?: 1.0) * baseUnit(item.unit).second)

/** [cents] = Summe der bekannten Zutaten (null = keine bekannt), [unknown] = Zutaten ohne Preis oder Menge. */
data class MealCost(val cents: Int?, val unknown: List<String>)

fun mealCost(used: List<Ingredient>, prices: Map<String, Double>): MealCost {
    var sum = 0.0
    var known = 0
    val unknown = mutableListOf<String>()
    used.filter { it.amount == null || it.amount > 0 }.forEach { i ->
        val price = prices[priceKey(i.name, i.unit)]
        if (price == null || i.amount == null) unknown += i.name
        else {
            sum += price * i.amount * baseUnit(i.unit).second
            known++
        }
    }
    return MealCost(if (known == 0) null else Math.round(sum).toInt(), unknown)
}

/** „3“, „3,5“, „3,50“ → Cent; sonst null. */
fun parseCents(text: String): Int? =
    Regex("(\\d{1,4})(?:[.,](\\d{0,2}))?").matchEntire(text.trim())?.let { m ->
        m.groupValues[1].toInt() * 100 + m.groupValues[2].padEnd(2, '0').toInt()
    }

/** Währungszeichen der Küche (Optionen → Küche, Standard €); wird beim Start aus dem Speicher gesetzt. */
object Currency {
    @Volatile var symbol: String = "€"
    val options = listOf("€", "$", "£", "CHF", "¥", "kr", "zł")
}

/** „3,50“ ohne Währung (für Eingabefelder). */
fun formatCents(cents: Int) = "${cents / 100},${(cents % 100).toString().padStart(2, '0')}"

fun formatEuro(cents: Int) = formatCents(cents) + " " + Currency.symbol

// ---- Protokoll und Monatsübersicht ----

/** Eine gegessene Mahlzeit. [cents] null = Preis unbekannt; [used] = tatsächlich vom Vorrat Abgezogenes (für die Rücknahme). */
data class MealRecord(
    val day: LocalDate,
    val meal: Meal,
    val away: Boolean,
    val cents: Int?,
    val unknown: Int = 0,
    val dish: String? = null,
    val used: List<Ingredient> = emptyList(),
    val kcal: Int? = null,
    val facts: Facts? = null,
    /** Uhrzeit des Eintrags (ältere haben keine) und ob er nachträglich geändert wurde (seit 1.42.0). */
    val time: java.time.LocalTime? = null,
    val edited: Boolean = false,
    /** Auswärts: Gewicht der Portion in g (optional); der Name des Gerichts steht in [dish]. */
    val grams: Int? = null,
    /** Gegessene Zutaten (seit 1.45.0); [used] ist nur, was davon wirklich vom Vorrat abging. */
    val eaten: List<Ingredient> = emptyList(),
)

/** Was [cook] wirklich abgezogen hat (Vorrat vorher minus nachher). */
fun deducted(before: List<Ingredient>, after: List<Ingredient>): List<Ingredient> = before.zip(after).mapNotNull { (a, b) ->
    val d = (a.amount ?: return@mapNotNull null) - (b.amount ?: return@mapNotNull null)
    if (d > 0) Ingredient(a.name, d, a.unit) else null
}

data class MonthCost(val month: YearMonth, val away: Int, val cooked: Int, val incomplete: Int, val snacks: Int = 0) {
    val total get() = away + cooked + snacks
}

/** Monatssummen, neuester zuerst. [MonthCost.incomplete] zählt Mahlzeiten mit unbekanntem (Teil-)Preis. */
fun monthCosts(records: List<MealRecord>, snacks: List<Snack> = emptyList()): List<MonthCost> =
    (records.map { YearMonth.from(it.day) } + snacks.map { YearMonth.from(it.day) }).distinct().map { month ->
        val r = records.filter { YearMonth.from(it.day) == month }
        MonthCost(
            month,
            r.filter { it.away }.sumOf { it.cents ?: 0 },
            r.filter { !it.away }.sumOf { it.cents ?: 0 },
            r.count { it.cents == null || it.unknown > 0 },
            snacks.filter { YearMonth.from(it.day) == month }.sumOf { it.cents },
        )
    }.sortedByDescending { it.month }

// ---- Kassenbon von Hand ----

data class ReceiptLine(val item: Ingredient, val cents: Int?)

private val ReceiptPrice = Regex("^(.*?)\\s+(\\d{1,4}[.,]\\d{2})\\s*(?:€|EUR)?(?:\\s+[A-Z])?$")
private val ReceiptSkip = Regex("^(summe|total|gesamt|zu zahlen|ec\\b|bar\\b|karte|mwst|rückgeld)", RegexOption.IGNORE_CASE)

/** Eine Zeile je Posten, z. B. „500 g Nudeln 1,29“; Preis optional, Summenzeilen werden übergangen. */
fun parseReceipt(text: String): List<ReceiptLine> = text.lines().map(String::trim)
    .filter { it.isNotEmpty() && !ReceiptSkip.containsMatchIn(it) }
    .mapNotNull { line ->
        val m = ReceiptPrice.matchEntire(line)
        val item = parseIngredient(m?.groupValues?.get(1) ?: line) ?: return@mapNotNull null
        ReceiptLine(item, m?.let { parseCents(it.groupValues[2]) })
    }

/** Zurück in die Eingabezeile, z. B. „500 g Nudeln 1,29“. */
fun receiptText(line: ReceiptLine) = formatIngredient(line.item) + (line.cents?.let { " " + formatCents(it) } ?: "")

/** So lange fliegt eine bestätigte oder verworfene Karteikarte hinaus. */
const val CARD_OUT_MS = 220

/** Prüfen der Posten Karte für Karte; [accepted] ist, was (ggf. bearbeitet) übernommen wurde. */
data class ReceiptReview(val cards: List<ReceiptLine>, val index: Int = 0, val accepted: List<ReceiptLine> = emptyList()) {
    val current get() = cards.getOrNull(index)
    val remaining get() = cards.drop(index)
    val counter get() = "${index + 1} von ${cards.size}"
    val discarded get() = index - accepted.size
    fun accept(line: ReceiptLine) = copy(index = index + 1, accepted = accepted + line)
    fun discard() = copy(index = index + 1)
}

// ---- Küche: drei Seiten ----

enum class KitchenPage(val label: String) { Overview("Übersicht"), Recipes("Rezepte"), Pantry("Vorrat") }

/** Füllstand einer Standardsache zur Mindestmenge (0..1) für den Balken; null = kein Balken. „viel“ gilt als voll. */
fun stapleShare(item: Ingredient): Float? {
    val minimum = item.minimum?.takeIf { item.staple && it > 0 } ?: return null
    if (item.stock == Stock.Plenty) return 1f
    val amount = effectiveAmount(item) ?: return null
    return (amount / minimum).toFloat().coerceIn(0f, 1f)
}

/*
 * Nährwerttabelle und Berechnungen daraus.
 *
 * Nährwerte (seit 1.33.0), komplett lokal: Tabelle res/raw/naehrwerte.csv (grobe Richtwerte je 100 g). Nur grobe
 * Orientierung, keine Ernährungsberatung. Zutaten ohne Tabelleneintrag oder ohne Menge zählen nicht.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.KitchenCodec.decodeDishes
import de.oscar.tagesplan.kueche.logik.KitchenCodec.encodeDishes
import de.oscar.tagesplan.kueche.logik.NutritionLabel.factsKey
import de.oscar.tagesplan.kueche.logik.OverviewStats.DEFAULT_KCAL_GOAL
import java.time.LocalDate
import java.util.Locale

/**
 * Nährstoffe mit Einheit, Kürzel für Balken und Standard-Tagesrichtwert (Erwachsene, gerundet). Namen nie ändern (gespeichert).
 *
 * @property title Titel
 * @property unit Einheit
 * @property short Kurzname
 * @property dailyDefault Standard-Tagesrichtwert
 */
enum class Nutrient(val title: String, val unit: String, val short: String, val dailyDefault: Double) {
    Protein("Eiweiß", "g", "EW", 57.0),
    Fiber("Ballaststoffe", "g", "BS", 30.0),
    VitaminC("Vitamin C", "mg", "C", 100.0),
    Iron("Eisen", "mg", "Fe", 12.5),
    Calcium("Calcium", "mg", "Ca", 1000.0),
    Magnesium("Magnesium", "mg", "Mg", 350.0),
    VitaminA("Vitamin A", "µg", "A", 850.0),
    VitaminB12("Vitamin B12", "µg", "B12", 4.0),
    Potassium("Kalium", "mg", "K", 4000.0),
}

/**
 * Eine Zutat der Tabelle: Name, weitere Namen, Gramm je Stück, Werte je 100 g.
 *
 * @property name Name
 * @property aliases weitere Namen
 * @property pieceGrams Gramm je Stück, null = unbekannt
 * @property per100 Werte je 100 g
 * @property kcal Kalorien
 */
data class Food(val name: String, val aliases: List<String>, val pieceGrams: Double?, val per100: Map<Nutrient, Double>, val kcal: Double = 0.0)

/**
 * Eine als gekocht eingetragene Mahlzeit: Tag, Rezeptname, tatsächlich verwendete Mengen.
 *
 * @property day betroffener Tag
 * @property name Name
 * @property used verwendete Mengen
 */
data class CookedMeal(val day: LocalDate, val name: String, val used: List<Ingredient>)

/** Nährwerttabelle und Berechnungen daraus. */
object NutritionRules {
    /** Tage der Wochenübersicht (heute mitgezählt). */
    const val NUTRITION_DAYS = 7

    /** Gekochte Rezepte decken grob diesen Teil des Tagesbedarfs (eine Hauptmahlzeit). */
    const val NUTRITION_MEAL_SHARE = 1.0 / 3

    /** Unter diesem Anteil am Richtwert gilt ein Nährstoff als knapp. */
    const val NUTRIENT_LOW_SHARE = 0.6

    /** So viele knappste Nährstoffe bekommen Vorschläge, je so viele Zutaten. */
    const val SUGGEST_NUTRIENTS = 3

    /** So viele Vorschläge je knappem Nährstoff */
    const val SUGGEST_FOODS = 3

    /** Gekochte Mahlzeiten bleiben so lange gespeichert. */
    const val COOKED_KEEP_DAYS = 400L // für das Netzdiagramm der Vorwochen im Recap

    /** Grobe Umrechnung in Gramm je Einheit (ml und l wie Wasser). Stück: Wert aus der Tabelle, sonst [PIECE_GRAMS_DEFAULT]. */
    val UNIT_GRAMS = mapOf(
        "g" to 1.0, "kg" to 1000.0, "ml" to 1.0, "l" to 1000.0,
        "el" to 15.0, "tl" to 5.0, "prise" to 0.5,
        "dose" to 400.0, "dosen" to 400.0, "pck" to 250.0, "bund" to 50.0, "glas" to 350.0,
    )

    /** Gewicht eines Stücks, wenn die Tabelle keines kennt */
    const val PIECE_GRAMS_DEFAULT = 100.0

    /** Kalorien einer Zutatenliste; null, wenn keine Zutat mit Menge in der Tabelle steht. */
    /** Kochöl und Co. kommen in keiner Zutatenliste vor: gekochte Gerichte rechnen immer etwas mehr Kalorien. */
    const val COOK_EXTRA = 1.10

    /**
     * Tabelle lesen (Zeilen mit # und leere Zeilen werden übersprungen, kaputte Zeilen auch).
     *
     * @param text Text
     * @return Zutaten
     */
    fun parseNutritionTable(text: String): List<Food> = text.lines().mapNotNull { line ->
        if (line.isBlank() || line.trimStart().startsWith("#")) return@mapNotNull null
        val f = line.split(';')
        if (f.size != 4 + Nutrient.entries.size) return@mapNotNull null
        val values = Nutrient.entries.mapIndexed { i, n -> n to (f[3 + i].toDoubleOrNull() ?: return@mapNotNull null) }.toMap()
        Food(f[0].trim(), f[1].split(',').map(::norm).filter(String::isNotEmpty), f[2].toDoubleOrNull(), values, f.last().toDoubleOrNull() ?: return@mapNotNull null)
    }

    /**
     * Passende Zutat: erst genauer Name oder Alias, sonst ein Name/Alias als ganzes Wort im Zutatennamen („rote Paprika“).
     *
     * @param table Nährwerttabelle
     * @param name Name
     * @return Eintrag oder null
     */
    fun findFood(table: List<Food>, name: String): Food? {
        val n = norm(name)
        table.firstOrNull { norm(it.name) == n || n in it.aliases }?.let { return it }
        val words = n.split(Regex("[\\s,-]+")).toSet()
        return table.firstOrNull { f -> (listOf(norm(f.name)) + f.aliases).any { it in words } }
    }

    /**
     * Grob in Gramm; null ohne Menge (zählt dann nicht).
     *
     * @param i Zutat
     * @param food Eintrag der Nährwerttabelle
     * @return Gramm oder null
     */
    fun gramsOf(i: Ingredient, food: Food?): Double? {
        val amount = i.amount ?: return null
        val unit = norm(i.unit)
        val per = UNIT_GRAMS[unit] ?: food?.pieceGrams ?: PIECE_GRAMS_DEFAULT // „Stk“ oder leer = Stück
        return amount * per
    }

    /**
     * Nährstoffe einer Zutatenliste (Rezept oder gekochte Mahlzeit). Eigene Angaben je 100 g ([facts], Schlüssel [factsKey])
     * gehen vor, was dort fehlt, kommt als Schätzung aus der Tabelle.
     *
     * @param ingredients Zutaten
     * @param table Nährwerttabelle
     * @param facts eigene Werte je Zutat
     * @return Menge je Nährstoff
     */
    fun nutrientsOf(ingredients: List<Ingredient>, table: List<Food>, facts: Map<String, Facts> = emptyMap()): Map<Nutrient, Double> {
        val sum = Nutrient.entries.associateWith { 0.0 }.toMutableMap()
        ingredients.forEach { i ->
            val own = facts[factsKey(i.name)]
            val food = findFood(table, i.name)
            if (own == null && food == null) return@forEach
            val g = gramsOf(i, food) ?: return@forEach
            Nutrient.entries.forEach { n ->
                val v = own?.nutrients?.get(n) ?: food?.per100?.get(n) ?: return@forEach
                sum[n] = sum.getValue(n) + v * g / 100
            }
        }
        return sum
    }

    /**
     * Kalorien einer selbst gekochten Mahlzeit: [kcalOf] plus [COOK_EXTRA].
     *
     * @param ingredients Zutaten
     * @param table Nährwerttabelle
     * @param facts eigene Werte je Zutat
     * @return Kalorien oder null
     */
    fun cookedKcal(ingredients: List<Ingredient>, table: List<Food>, facts: Map<String, Facts> = emptyMap()): Int? =
        kcalOf(ingredients, table, facts)?.let { Math.round(it * COOK_EXTRA).toInt() }

    /**
     * Kalorien einer Zutatenliste.
     *
     * @param ingredients Zutaten
     * @param table Nährwerttabelle
     * @param facts eigene Werte je Zutat
     * @return Kalorien oder null
     */
    fun kcalOf(ingredients: List<Ingredient>, table: List<Food>, facts: Map<String, Facts> = emptyMap()): Int? = ingredients.mapNotNull { i ->
        val food = findFood(table, i.name)
        val per100 = facts[factsKey(i.name)]?.kcal ?: food?.kcal ?: return@mapNotNull null
        gramsOf(i, food)?.let { per100 * it / 100 }
    }.takeIf { it.isNotEmpty() }?.sum()?.let { Math.round(it).toInt() }

    /**
     * Anteil einer Mahlzeit am Richtwert einer Mahlzeit (Tagesrichtwert × [NUTRITION_MEAL_SHARE]) für die Rezept-Balken.
     *
     * @param values Werte
     * @param daily Tagesrichtwerte je Nährstoff
     * @return Anteil je Nährstoff
     */
    fun mealShares(values: Map<Nutrient, Double>, daily: Map<Nutrient, Double>): Map<Nutrient, Double> =
        Nutrient.entries.associateWith { n -> (values[n] ?: 0.0) / ((daily[n] ?: n.dailyDefault) * NUTRITION_MEAL_SHARE) }

    /**
     * Gekochte Mahlzeiten der letzten [NUTRITION_DAYS] Tage (heute mitgezählt).
     *
     * @param meals gekochte Mahlzeiten
     * @param today heutiges Datum
     * @return Mahlzeiten
     */
    fun recentMeals(meals: List<CookedMeal>, today: LocalDate): List<CookedMeal> =
        meals.filter { !it.day.isAfter(today) && it.day.isAfter(today.minusDays(NUTRITION_DAYS.toLong())) }

    /**
     * Wochen-Anteile je Nährstoff: Summe der Mahlzeiten / (Tagesrichtwert × Tage × Anteil einer Mahlzeit).
     *
     * @param meals gekochte Mahlzeiten
     * @param today heutiges Datum
     * @param table Nährwerttabelle
     * @param daily Tagesrichtwerte je Nährstoff
     * @param facts eigene Werte je Zutat
     * @param away true = auswärts gegessen
     * @param kcalGoal Kalorienziel pro Tag
     * @return Anteil je Nährstoff
     */
    fun weekShares(
        meals: List<CookedMeal>,
        today: LocalDate,
        table: List<Food>,
        daily: Map<Nutrient, Double>,
        facts: Map<String, Facts> = emptyMap(),
        away: List<MealRecord> = emptyList(),
        kcalGoal: Int = DEFAULT_KCAL_GOAL,
    ): Map<Nutrient, Double> {
        val total = Nutrient.entries.associateWith { 0.0 }.toMutableMap()
        recentMeals(meals, today).forEach { m -> nutrientsOf(m.used, table, facts).forEach { (n, v) -> total[n] = total.getValue(n) + v } }
        away.filter { (it.away || it.facts != null) && !it.day.isAfter(today) && it.day.isAfter(today.minusDays(NUTRITION_DAYS.toLong())) }
            .forEach { r -> awayNutrients(r)?.forEach { (n, v) -> total[n] = total.getValue(n) + v } }
        return Nutrient.entries.associateWith { n -> total.getValue(n) / ((daily[n] ?: n.dailyDefault) * NUTRITION_DAYS * NUTRITION_MEAL_SHARE) }
    }

    /**
     * Nährstoffe einer auswärts gegessenen Mahlzeit: nur gelesene (Foto) oder online geschätzte Werte aus [MealRecord.facts].
     * Nichts wird aus Kalorien oder Gewicht erraten; ohne Angaben null (seit 1.43.0).
     *
     * @param r eingetragene Mahlzeit
     * @return Werte oder null
     */
    fun awayNutrients(r: MealRecord): Map<Nutrient, Double>? = r.facts?.nutrients?.takeIf { it.isNotEmpty() }

    /**
     * Die knappsten Nährstoffe (unter [NUTRIENT_LOW_SHARE]), knappster zuerst.
     *
     * @param shares Anteil je Nährstoff (1 = 100 %)
     * @return Nährstoffe
     */
    fun lowNutrients(shares: Map<Nutrient, Double>): List<Nutrient> =
        shares.filter { it.value < NUTRIENT_LOW_SHARE }.entries.sortedBy { it.value }.map { it.key }.take(SUGGEST_NUTRIENTS)

    /**
     * Vorschläge für [nutrient]: Zutaten mit viel davon je 100 g; Zutaten aus [preferred] (Vorrat, Rezepte) zuerst,
     * solange sie nennenswert beitragen (mindestens ein Viertel des besten Werts).
     *
     * @param nutrient Nährstoff
     * @param table Nährwerttabelle
     * @param preferred bevorzugte Zutaten
     * @return Zutaten
     */
    fun suggestFoods(nutrient: Nutrient, table: List<Food>, preferred: Collection<String>): List<Food> {
        val best = table.maxOfOrNull { it.per100.getValue(nutrient) } ?: return emptyList()
        if (best <= 0) return emptyList()
        val known = table.filter { f -> preferred.any { findFood(listOf(f), it) != null } }.toSet()
        return table.filter { it.per100.getValue(nutrient) > 0 }
            .sortedWith(compareByDescending<Food> { it in known && it.per100.getValue(nutrient) >= best / 4 }.thenByDescending { it.per100.getValue(nutrient) })
            .take(SUGGEST_FOODS)
    }

    /**
     * Wert für die Anzeige: „12 mg“, „0,5 µg“.
     *
     * @param n Anzahl bzw. Wert
     * @param value Wert
     * @return Text
     */
    fun formatNutrient(n: Nutrient, value: Double): String =
        (if (value >= 10) "%.0f" else "%.1f").format(Locale.GERMAN, value).removeSuffix(",0") + " " + n.unit

    // Speicherformat der Richtwerte: „Name=Wert“ je Eintrag.
    /**
     * Richtwerte als Speichereinträge.
     *
     * @param refs Richtwerte je Nährstoff
     * @return Menge aus „Name=Wert“
     */
    fun encodeNutrientRefs(refs: Map<Nutrient, Double>) = refs.map { (n, v) -> "${n.name}=$v" }.toSet()

    /**
     * Liest die Richtwerte.
     *
     * @param set gespeicherte Einträge „Name=Wert“
     * @return Wert je Nährstoff
     */
    fun decodeNutrientRefs(set: Set<String>): Map<Nutrient, Double> = set.mapNotNull { e ->
        val (k, v) = e.split('=', limit = 2).takeIf { it.size == 2 } ?: return@mapNotNull null
        val n = Nutrient.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
        v.toDoubleOrNull()?.takeIf { it > 0 }?.let { n to it }
    }.toMap()

    // Gekochte Mahlzeiten: gleiches Format wie Rezepte (Tag statt ID, Kochzeit 0).
    /**
     * Gekochtes als Speichertext.
     *
     * @param meals gekochte Mahlzeiten
     * @return Text
     */
    fun encodeCooked(meals: List<CookedMeal>) = encodeDishes(meals.map { Dish(it.day.toString(), it.name, it.used, 0) })

    /**
     * Liest das Gekochte.
     *
     * @param text Text
     * @return Mahlzeiten
     */
    fun decodeCooked(text: String): List<CookedMeal> = decodeDishes(text).orEmpty().mapNotNull { d ->
        runCatching { LocalDate.parse(d.id) }.getOrNull()?.let { CookedMeal(it, d.name, d.ingredients) }
    }

    /**
     * Vergleichsform eines Namens.
     *
     * @param s Text
     * @return Name klein ohne Randleerzeichen
     */
    private fun norm(s: String) = s.trim().lowercase(Locale.GERMAN)
}

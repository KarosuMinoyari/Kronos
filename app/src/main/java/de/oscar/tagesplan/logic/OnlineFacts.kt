package de.oscar.tagesplan.logic

import org.json.JSONObject

/*
 * Online-Schätzung (seit 1.43.0): Nährwerte eines Auswärts-Gerichts aus der freien Datenbank Open Food Facts, nur auf
 * Knopfdruck. Gesendet wird allein der Name des Gerichts. Das Parsen ist reine Logik und getestet.
 */

/** Ohne Gewichtsangabe gilt diese Portion in g. */
const val ONLINE_DEFAULT_GRAMS = 350.0
/** Mindestens so viele Treffer mit Kalorien, sonst gilt die Schätzung als zu unsicher. */
const val ONLINE_MIN_HITS = 2

/** Open-Food-Facts-Schlüssel je 100 g → Nährstoff und Faktor in die App-Einheit (OFF nennt Mineralstoffe und Vitamine in g). */
private val OffKeys = mapOf(
    Nutrient.Protein to ("proteins_100g" to 1.0),
    Nutrient.Fiber to ("fiber_100g" to 1.0),
    Nutrient.VitaminC to ("vitamin-c_100g" to 1e3),
    Nutrient.Iron to ("iron_100g" to 1e3),
    Nutrient.Calcium to ("calcium_100g" to 1e3),
    Nutrient.Magnesium to ("magnesium_100g" to 1e3),
    Nutrient.VitaminA to ("vitamin-a_100g" to 1e6),
    Nutrient.VitaminB12 to ("vitamin-b12_100g" to 1e6),
    Nutrient.Potassium to ("potassium_100g" to 1e3),
)

/**
 * Mittel aus den Treffern der Suche, hochgerechnet auf [grams] (ohne Angabe [ONLINE_DEFAULT_GRAMS]). Ein Nährstoff zählt nur,
 * wenn ihn mindestens ein Treffer nennt: nichts wird erfunden. Unlesbar oder zu wenige Treffer mit Kalorien = null.
 */
fun parseOnlineFacts(json: String, grams: Double?): Facts? = runCatching {
    val products = JSONObject(json).getJSONArray("products")
    val items = List(products.length()) { products.getJSONObject(it).optJSONObject("nutriments") }.filterNotNull()
    fun avg(key: String): Double? = items.mapNotNull { o -> o.optDouble(key, Double.NaN).takeIf { !it.isNaN() && it >= 0 } }.takeIf { it.isNotEmpty() }?.average()
    val kcals = items.mapNotNull { o -> o.optDouble("energy-kcal_100g", Double.NaN).takeIf { !it.isNaN() && it in 1.0..900.0 } }
    if (kcals.size < ONLINE_MIN_HITS) return@runCatching null
    val f = (grams?.takeIf { it > 0 } ?: ONLINE_DEFAULT_GRAMS) / 100
    Facts(
        kcals.average() * f,
        avg("fat_100g")?.times(f),
        avg("carbohydrates_100g")?.times(f),
        OffKeys.mapNotNull { (n, e) -> avg(e.first)?.let { n to it * e.second * f } }.toMap(),
    )
}.getOrNull()

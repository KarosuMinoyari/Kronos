/*
 * Liest und rechnet Antworten von Open Food Facts um.
 *
 * Open Food Facts (seit 1.43.0 Schätzung, seit 1.46.0 Suche mit Auswahl), nur auf Knopfdruck. Gesendet wird allein der
 * Name des Gerichts. Parsen und Umrechnen sind reine Logik und getestet.
 */
package de.oscar.tagesplan.kueche.logik

import org.json.JSONObject

/**
 * Ein Treffer: Werte je 100 g und, falls genannt, die Portionsgröße in g.
 *
 * @property name Name
 * @property brand Marke
 * @property per100 Werte je 100 g
 * @property servingGrams Portionsgröße in g, null = unbekannt
 */
data class OffHit(val name: String, val brand: String, val per100: Facts, val servingGrams: Double?)

/** Liest und rechnet Antworten von Open Food Facts um. */
object OffResults {
    /** Ohne Gewichtsangabe gilt diese Portion in g. */
    const val ONLINE_DEFAULT_GRAMS = 350.0

    /** Mindestens so viele Treffer mit Kalorien, sonst gilt die Schätzung als zu unsicher. */
    const val ONLINE_MIN_HITS = 2

    /** So viele Treffer stehen höchstens in der Auswahl. */
    const val ONLINE_LIST_SIZE = 5

    /** Open-Food-Facts-Schlüssel (ohne „_100g“) → Nährstoff und Faktor in die App-Einheit (Mineralstoffe und Vitamine in g). */
    private val OffKeys = mapOf(
        Nutrient.Protein to ("proteins" to 1.0),
        Nutrient.Fiber to ("fiber" to 1.0),
        Nutrient.VitaminC to ("vitamin-c" to 1e3),
        Nutrient.Iron to ("iron" to 1e3),
        Nutrient.Calcium to ("calcium" to 1e3),
        Nutrient.Magnesium to ("magnesium" to 1e3),
        Nutrient.VitaminA to ("vitamin-a" to 1e6),
        Nutrient.VitaminB12 to ("vitamin-b12" to 1e6),
        Nutrient.Potassium to ("potassium" to 1e3),
    )

    /** Portionsangabe in g oder ml */
    private val ServingText = Regex("(\\d+(?:[.,]\\d+)?)\\s*(g|ml)\\b", RegexOption.IGNORE_CASE)

    /**
     * Treffer mit Namen und Kalorien; unlesbare Antwort = null, nichts gefunden = leere Liste.
     *
     * @param json JSON-Text
     * @return Treffer oder null
     */
    fun parseOffHits(json: String): List<OffHit>? = runCatching {
        entries(json).mapNotNull { o ->
            val n = o.optJSONObject("nutriments") ?: return@mapNotNull null
            val name = o.optString("product_name").trim().ifEmpty { return@mapNotNull null }
            val serving = servingOf(o)
            // Je 100 g; fehlt das, aus dem Wert je Portion zurückgerechnet.
            /**
             * Wert je 100 g, notfalls aus der Portion.
             *
             * @param key Schlüssel
             * @return Wert oder null
             */
            fun per100(key: String) = n.number("${key}_100g") ?: serving?.let { s -> n.number("${key}_serving")?.times(100 / s) }
            val kcal = per100("energy-kcal")?.takeIf { it in 1.0..900.0 } ?: return@mapNotNull null
            val facts = Facts(
                kcal, per100("fat"), per100("carbohydrates"),
                OffKeys.mapNotNull { (nutrient, e) -> per100(e.first)?.let { nutrient to it * e.second } }.toMap(),
            )
            val brands = o.optJSONArray("brands")?.optString(0) ?: o.optString("brands").substringBefore(',')
            OffHit(name, brands.removePrefix("xx:").trim(), facts, serving)
        }.take(ONLINE_LIST_SIZE)
    }.getOrNull()

    /**
     * Gegessene Menge in g aus Gramm oder Portionen; null ohne gültige Eingabe (oder Portionen ohne Portionsgröße).
     *
     * @param amount Mengenfeld als Text
     * @param portions true = Menge in Portionen
     * @param serving Portionsgröße in g
     * @return Gramm oder null
     */
    fun eatenGrams(amount: String, portions: Boolean, serving: Double?): Double? {
        val a = amount.trim().replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 } ?: return null
        return if (portions) serving?.times(a) else a
    }

    /**
     * Werte je 100 g auf [grams] umrechnen.
     *
     * @param per100 Werte je 100 g
     * @param grams Menge in Gramm
     * @return umgerechnete Werte
     */
    fun scaleFacts(per100: Facts, grams: Double): Facts {
        val f = grams / 100
        return Facts(per100.kcal?.times(f), per100.fat?.times(f), per100.carbs?.times(f), per100.nutrients.mapValues { it.value * f })
    }

    /**
     * Schätzung in vorhandene Angaben einfügen: was schon da ist (getippt, gelesen), bleibt.
     *
     * @param r eingetragene Mahlzeit
     * @param estimate geschätzte Werte
     * @return ergänzter Eintrag
     */
    fun withEstimate(r: MealRecord, estimate: Facts): MealRecord {
        val old = r.facts
        val kcal = r.kcal?.toDouble() ?: old?.kcal ?: estimate.kcal
        val facts = Facts(kcal, old?.fat ?: estimate.fat, old?.carbs ?: estimate.carbs, estimate.nutrients + old?.nutrients.orEmpty())
        return r.copy(facts = facts, kcal = kcal?.let { Math.round(it).toInt() })
    }

    /**
     * Mittel aus den Treffern der Suche, hochgerechnet auf [grams] (ohne Angabe [ONLINE_DEFAULT_GRAMS]). Ein Nährstoff zählt nur,
     * wenn ihn mindestens ein Treffer nennt: nichts wird erfunden. Unlesbar oder zu wenige Treffer mit Kalorien = null.
     *
     * @param json JSON-Text
     * @param grams Menge in Gramm
     * @return Werte oder null
     */
    fun parseOnlineFacts(json: String, grams: Double?): Facts? = runCatching {
        val items = entries(json).mapNotNull { it.optJSONObject("nutriments") }
        /**
         * Mittel eines Werts über die Treffer.
         *
         * @param key Schlüssel
         * @return Mittel oder null
         */
        fun avg(key: String): Double? = items.mapNotNull { it.number("${key}_100g") }.takeIf { it.isNotEmpty() }?.average()
        val kcals = items.mapNotNull { o -> o.number("energy-kcal_100g")?.takeIf { it in 1.0..900.0 } }
        if (kcals.size < ONLINE_MIN_HITS) return@runCatching null
        val per100 = Facts(
            kcals.average(), avg("fat"), avg("carbohydrates"),
            OffKeys.mapNotNull { (n, e) -> avg(e.first)?.let { n to it * e.second } }.toMap(),
        )
        scaleFacts(per100, grams?.takeIf { it > 0 } ?: ONLINE_DEFAULT_GRAMS)
    }.getOrNull()

    /**
     * Suchdienst („hits“) oder die ältere Antwortform („products“).
     *
     * @param json JSON-Text
     * @return Einträge der Trefferliste
     */
    private fun entries(json: String): List<JSONObject> {
        val root = JSONObject(json)
        val list = root.optJSONArray("hits") ?: root.getJSONArray("products")
        return List(list.length()) { list.getJSONObject(it) }
    }

    /**
     * Nicht-negative Zahl eines Felds.
     *
     * @param key Schlüssel
     * @return Zahl oder null
     */
    private fun JSONObject.number(key: String): Double? = optDouble(key, Double.NaN).takeIf { !it.isNaN() && it >= 0 }

    /**
     * Portionsgröße eines Treffers.
     *
     * @param o Objekt aus der Datei
     * @return Gramm oder null
     */
    private fun servingOf(o: JSONObject): Double? =
        (o.number("serving_quantity") ?: ServingText.find(o.optString("serving_size"))?.groupValues?.get(1)?.replace(',', '.')?.toDoubleOrNull())
            ?.takeIf { it > 0 }
}

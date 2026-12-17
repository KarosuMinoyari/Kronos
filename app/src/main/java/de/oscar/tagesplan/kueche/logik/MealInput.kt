/*
 * Eingabestand beim Eintragen einer Mahlzeit.
 */
/*
 * Eingabestand der Essens-Auswahl und des Snack-Knopfs (seit 1.42.0). Reine Daten mit Speicherformat, damit er Entsperren,
 * Galerie und Kamera übersteht: der ViewModel der Karte legt ihn im gespeicherten Zustand ab.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.global.logik.Meal
import de.oscar.tagesplan.kueche.logik.KitchenCodec.decodePantry
import de.oscar.tagesplan.kueche.logik.KitchenCodec.encodePantry
import de.oscar.tagesplan.kueche.logik.NutritionLabel.decodeFact
import de.oscar.tagesplan.kueche.logik.NutritionLabel.encodeFact
import org.json.JSONObject

/** Was gerade eingegeben wird. */
enum class InputKind { None, Meal, Snack }

/**
 * Felder werden mit dem Namen des Eingabefelds („Price“, „Kcal“ …) angesprochen.
 *
 * @property kind Art
 * @property meal Mahlzeit
 * @property away true = auswärts gegessen
 * @property typed getippte Werte je Feld
 * @property target Name des gewählten Feldes
 * @property read vom Foto gelesene Felder
 * @property extras weitere Nährstoffe
 * @property dishId ID des Rezepts
 * @property amounts Mengen der Zutaten
 * @property snackId ID des Snacks, der geändert wird
 */
data class MealInput(
    val kind: InputKind = InputKind.None,
    val meal: Meal? = null,
    val away: Boolean = false,
    val typed: Map<String, String> = emptyMap(),
    val target: String = "Kcal",
    val read: Set<String> = emptySet(),
    val extras: Map<Nutrient, Double> = emptyMap(),
    val dishId: String? = null,
    val amounts: List<Ingredient> = emptyList(),
    /** Snack, der gerade geändert wird (null = neuer). */
    val snackId: Long? = null,
) {
    val active get() = kind != InputKind.None

    /**
     * Eingabestand als Text.
     *
     * @return JSON-Text
     */
    fun encode(): String = JSONObject()
        .put("kind", kind.name).put("meal", meal?.name).put("away", away)
        .put("typed", JSONObject(typed)).put("target", target).put("read", read.joinToString(","))
        .put("extras", encodeFact(Facts(nutrients = extras))).put("dish", dishId).put("amounts", encodePantry(amounts))
        .put("snack", snackId ?: JSONObject.NULL)
        .toString()

    /** Liest den Eingabestand. */
    companion object {
        /**
         * Unlesbarer oder fehlender Text = leere Eingabe, nie ein Absturz.
         *
         * @param text Text, null = keiner
         * @return Eingabestand
         */
        fun decode(text: String?): MealInput = runCatching {
            val o = JSONObject(text!!)
            val typed = o.getJSONObject("typed")
            MealInput(
                InputKind.valueOf(o.getString("kind")),
                o.optString("meal").takeIf { it.isNotEmpty() && it != "null" }?.let { Meal.valueOf(it) },
                o.getBoolean("away"),
                typed.keys().asSequence().associateWith { typed.getString(it) },
                o.getString("target"),
                o.getString("read").split(',').filter { it.isNotEmpty() }.toSet(),
                decodeFact(o.getString("extras"))?.nutrients.orEmpty(),
                o.optString("dish").takeIf { it.isNotEmpty() && it != "null" },
                decodePantry(o.getString("amounts")).orEmpty(),
                if (o.isNull("snack")) null else o.getLong("snack"),
            )
        }.getOrDefault(MealInput())
    }
}

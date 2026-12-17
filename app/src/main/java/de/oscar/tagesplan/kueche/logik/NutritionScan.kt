/*
 * Wertet den erkannten Text einer Nährwerttabelle aus.
 *
 * Nährwerte von Fotos (seit 1.41.0): die lokale Texterkennung (Tesseract, ohne Netz) liefert Text, dieser Parser
 * macht daraus Zahlen. Das Foto wird nie gespeichert, nur diese Zahlen. Alles hier ist reine Logik und getestet.
 */
package de.oscar.tagesplan.kueche.logik

import de.oscar.tagesplan.kueche.logik.NutritionRules.findFood
import java.util.Locale

/**
 * Eigene Nährwerte einer Zutat (je 100 g) oder einer auswärts gegessenen Mahlzeit (insgesamt). Was fehlt (null bzw. nicht
 * in [nutrients]), schätzt die App aus der eingebauten Tabelle bzw. aus den Kalorien.
 *
 * @property kcal Kalorien
 * @property fat Fett
 * @property carbs Kohlenhydrate
 * @property nutrients Nährstoffe je Art
 */
data class Facts(
    val kcal: Double? = null,
    val fat: Double? = null,
    val carbs: Double? = null,
    val nutrients: Map<Nutrient, Double> = emptyMap(),
) {
    val isEmpty get() = kcal == null && fat == null && carbs == null && nutrients.isEmpty()

    /**
     * Angaben je Portion von [grams] auf je 100 g umrechnen.
     *
     * @param grams Menge in Gramm
     * @return Werte je 100 g
     */
    fun per100(grams: Double): Facts = if (grams <= 0) this else (100 / grams).let { f ->
        Facts(kcal?.times(f), fat?.times(f), carbs?.times(f), nutrients.mapValues { it.value * f })
    }
}

/** Ergebnis der Erkennung; gleiche Form wie [Facts], alles optional. */
typealias ScanResult = Facts

/** Wertet den erkannten Text einer Nährwerttabelle aus. */
object NutritionLabel {
    /** Längere Seite des Fotos vor der Erkennung: genug zum Lesen, wenig Rechenzeit und Akku. */
    const val SCAN_MAX_PX = 1800

    /** Umrechnung Kilojoule je Kilokalorie */
    const val KJ_PER_KCAL = 4.184

    /** Größere Werte gelten als Lesefehler. */
    const val SCAN_KCAL_MAX = 3000.0

    /** Mehr Gramm gelten als Lesefehler */
    const val SCAN_MASS_MAX = 1000.0

    /** Zahl mit Einheit in einer Zeile */
    private val NumUnit = Regex("(\\d+(?:[.,]\\d+)?)\\s*(kcal|kca[l1i]|kj|mcg|µg|ug|mg|g)(?![a-zäöüß])")

    /** Brennwert in kcal (auch bei verlesenem „l“) */
    private val KcalValue = Regex("(\\d+(?:[.,]\\d+)?)\\s*kca[l1i]")

    /** Brennwert in kJ */
    private val KjValue = Regex("(\\d+(?:[.,]\\d+)?)\\s*kj")

    /**
     * Liest Brennwert, Fett, Kohlenhydrate und die bekannten Nährstoffe aus dem erkannten Text (erste Spalte, meist je 100 g).
     *
     * @param text Text
     * @return gelesene Werte
     */
    fun parseNutritionText(text: String): ScanResult {
        val lines = text.replace('μ', 'µ').lowercase(Locale.GERMAN).lines().map(String::trim).filter(String::isNotEmpty)
        val kcal = lines.firstNotNullOfOrNull { KcalValue.find(it)?.let { m -> number(m.groupValues[1]) } }
            ?: lines.firstNotNullOfOrNull { KjValue.find(it)?.let { m -> number(m.groupValues[1]) / KJ_PER_KCAL } }

        /**
         * Erster Wert mit Masseneinheit hinter dem Namen, umgerechnet in [unit]; „davon …“-Zeilen zählen nicht.
         *
         * @param label Beschriftung
         * @param unit Einheit
         * @param skip Muster für zu überspringende Zeilen
         * @return Wert oder null
         */
        fun find(label: Regex, unit: String, skip: Regex? = null): Double? = lines.firstNotNullOfOrNull { line ->
            if (line.startsWith("davon") || skip?.containsMatchIn(line) == true) return@firstNotNullOfOrNull null
            val at = label.find(line) ?: return@firstNotNullOfOrNull null
            NumUnit.findAll(line, at.range.last + 1).firstNotNullOfOrNull { m ->
                val from = massFactor(m.groupValues[2]) ?: return@firstNotNullOfOrNull null
                number(m.groupValues[1]) * from / massFactor(unit)!!
            }
        }
        val unitOf = { n: Nutrient -> n.unit.replace('μ', 'µ') }
        return Facts(
            kcal?.takeIf { it in 0.0..SCAN_KCAL_MAX },
            find(Regex("fett"), "g", Regex("fettsäur"))?.takeIf { it <= SCAN_MASS_MAX },
            find(Regex("kohlenhydrat"), "g")?.takeIf { it <= SCAN_MASS_MAX },
            Nutrient.entries.mapNotNull { n -> find(labelOf(n), unitOf(n))?.takeIf { it >= 0 && it <= SCAN_MASS_MAX * 10 }?.let { n to it } }.toMap(),
        )
    }

    /**
     * Namen der Werte, die für [name] aus der Tabelle geschätzt werden, weil keine eigenen Angaben da sind.
     *
     * @param name Name
     * @param table Nährwerttabelle
     * @param facts eigene Nährwerte, null = keine
     * @return Namen der geschätzten Werte
     */
    fun estimatedNames(name: String, table: List<Food>, facts: Facts?): List<String> {
        findFood(table, name) ?: return emptyList()
        return listOfNotNull(if (facts?.kcal == null) "Kalorien" else null) +
            Nutrient.entries.filter { facts?.nutrients?.containsKey(it) != true }.map { it.title }
    }

    /**
     * „kcal|fett|kohlenhydrate|Nutrient=Wert,…“, leere Felder bleiben leer.
     *
     * @param f Nährwerte
     * @return Speichertext
     */
    fun encodeFact(f: Facts): String =
        listOf(f.kcal, f.fat, f.carbs).joinToString("|") { it?.toString().orEmpty() } + "|" + f.nutrients.entries.joinToString(",") { "${it.key.name}=${it.value}" }

    /**
     * Liest einen Nährwert-Eintrag.
     *
     * @param s Text
     * @return Werte oder null
     */
    fun decodeFact(s: String): Facts? = runCatching {
        val p = s.split('|')
        Facts(
            p[0].toDoubleOrNull(), p[1].toDoubleOrNull(), p[2].toDoubleOrNull(),
            p.getOrElse(3) { "" }.split(',').mapNotNull { e ->
                val (k, v) = e.split('=').takeIf { it.size == 2 } ?: return@mapNotNull null
                val n = Nutrient.entries.firstOrNull { it.name == k } ?: return@mapNotNull null
                v.toDoubleOrNull()?.let { n to it }
            }.toMap(),
        )
    }.getOrNull()

    /**
     * Vergleichsschlüssel einer Zutat.
     *
     * @param name Name
     * @return Name klein
     */
    fun factsKey(name: String) = name.trim().lowercase(Locale.GERMAN)

    /**
     * Alle eigenen Werte als Speichertext.
     *
     * @param all eigene Werte je Zutat
     * @return Text
     */
    fun encodeFacts(all: Map<String, Facts>) = all.entries.joinToString("\n") { "${clean(it.key)}\t${encodeFact(it.value)}" }

    /**
     * Liest alle eigenen Werte.
     *
     * @param text Text
     * @return Werte je Zutat
     */
    fun decodeFacts(text: String): Map<String, Facts> = text.lines().filter { it.isNotBlank() }.mapNotNull { line ->
        val (k, v) = line.split('\t').takeIf { it.size == 2 } ?: return@mapNotNull null
        decodeFact(v)?.let { k to it }
    }.toMap()

    /**
     * Zahl mit Komma oder Punkt lesen.
     *
     * @param s Text
     * @return Zahl
     */
    private fun number(s: String) = s.replace(',', '.').toDouble()

    /**
     * Umrechnung einer Einheit in Gramm.
     *
     * @param unit Einheit
     * @return Faktor oder null
     */
    private fun massFactor(unit: String): Double? = when (unit) {
        "g" -> 1.0
        "mg" -> 1e-3
        "µg", "ug", "mcg" -> 1e-6
        else -> null
    }

    /**
     * Suchmuster je Nährstoff; für neue Nährstoffe gilt ersatzweise ihr Name.
     *
     * @param n Anzahl bzw. Wert
     * @return Muster
     */
    private fun labelOf(n: Nutrient): Regex = Regex(
        when (n) {
            Nutrient.Protein -> "eiwei(ß|ss)|protein"
            Nutrient.Fiber -> "ballaststoff"
            Nutrient.VitaminC -> "vitamin\\s*c\\b"
            Nutrient.Iron -> "eisen"
            Nutrient.Calcium -> "calcium|kalzium"
            Nutrient.Magnesium -> "magnesium"
            Nutrient.VitaminA -> "vitamin\\s*a\\b"
            Nutrient.VitaminB12 -> "vitamin\\s*b\\s*12|b12"
            Nutrient.Potassium -> "kalium"
            else -> Regex.escape(n.title.lowercase(Locale.GERMAN))
        },
    )

    /**
     * Entfernt Trennzeichen aus einem Namen.
     *
     * @param s Text
     * @return bereinigter Text
     */
    private fun clean(s: String) = s.replace(Regex("[\t\n|=,]"), " ").trim()
}

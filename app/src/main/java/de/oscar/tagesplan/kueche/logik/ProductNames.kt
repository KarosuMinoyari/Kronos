/*
 * Bereinigt und lernt Produktnamen vom Bon.
 */
/*
 * Warennamen vom Kassenbon (seit 1.43.3): der Bon nennt Marke und Packung („Denner Poulet Familypack“), gewollt ist die
 * Zutat („Hühnerbrust“). Erst fliegen Füllwörter raus, dann gilt, was du schon einmal korrigiert hast (gemerkt je Name),
 * sonst eine kleine eingebaute Liste. Alles lokal; die Karteikarte bleibt der letzte Schritt.
 */
package de.oscar.tagesplan.kueche.logik

import java.util.Locale

/** Bereinigt und lernt Produktnamen vom Bon. */
object ProductNames {
    /** Marken, Ketten und Packungswörter, die keine Zutat sind. */
    private val NoiseWords = setOf(
        "familypack", "family", "pack", "packung", "maxi", "xl", "xxl", "gross", "grosspackung", "spar", "sparpack", "sparpackung",
        "bio", "naturaplan", "naturaline", "m-budget", "mbudget", "budget", "prix", "garantie", "qualité", "qualite", "premium",
        "denner", "coop", "migros", "aldi", "lidl", "spar", "volg", "ja", "fine", "food", "frisch", "frische", "extra", "classic",
        "stk", "st", "pkg", "pck",
    )

    /** Kleine Liste: Bon-Wort (kleingeschrieben) → Zutat. Eigene Korrekturen gehen vor. */
    private val BuiltIn = mapOf(
        "poulet" to "Hühnerbrust",
        "pouletbrust" to "Hühnerbrust",
        "poulet brust" to "Hühnerbrust",
        "pouletschenkel" to "Hühnerschenkel",
        "poulet schenkel" to "Hühnerschenkel",
        "gehacktes" to "Hackfleisch",
        "rindsgehacktes" to "Hackfleisch",
        "hackfleisch gemischt" to "Hackfleisch",
    )

    /**
     * Schlüssel für gemerkte Namen: klein, nur Buchstaben und einzelne Leerzeichen.
     *
     * @param name Name
     * @return Schlüssel
     */
    fun nameKey(name: String): String =
        name.lowercase(Locale.GERMAN).replace(Regex("[^\\p{L} ]"), " ").replace(Regex("\\s+"), " ").trim()

    /**
     * Füllwörter entfernen; bleibt nichts Lesbares übrig, gilt der Name wie er ist.
     *
     * @param name Name
     * @return bereinigter Name
     */
    fun cleanProductName(name: String): String {
        val kept = name.split(' ').filter { it.isNotBlank() && it.lowercase(Locale.GERMAN) !in NoiseWords }
        val cleaned = kept.joinToString(" ")
        return if (cleaned.count { it.isLetter() } < 2) name else cleaned
    }

    /**
     * Zutat für einen bereinigten Bon-Namen: erst gemerkte Korrektur, dann eingebaute Liste, sonst der Name selbst.
     *
     * @param name Name
     * @param learned gemerkte Namenskorrekturen
     * @return Zutatenname
     */
    fun friendlyName(name: String, learned: Map<String, String>): String {
        val key = nameKey(name)
        return learned[key] ?: BuiltIn[key] ?: name
    }

    /**
     * Namen aller Posten ersetzen (Menge und Preis bleiben).
     *
     * @param lines Posten
     * @param learned gemerkte Namenskorrekturen
     * @return Posten mit neuen Namen
     */
    fun applyNames(lines: List<ReceiptLine>, learned: Map<String, String>): List<ReceiptLine> =
        lines.map { it.copy(item = it.item.copy(name = friendlyName(it.item.name, learned))) }

    // Speicherformat: je Zeile „Schlüssel<TAB>Name“.
    /**
     * Gemerkte Namen als Speichertext.
     *
     * @param all Korrektur je Bon-Namen
     * @return Text
     */
    fun encodeNames(all: Map<String, String>) = all.entries.joinToString("\n") { "${it.key.replace(Regex("[\t\n]"), " ")}\t${it.value.replace(Regex("[\t\n]"), " ")}" }

    /**
     * Liest die gemerkten Namen.
     *
     * @param text Text
     * @return Korrektur je Schlüssel
     */
    fun decodeNames(text: String): Map<String, String> = text.lines().mapNotNull { line ->
        line.split('\t').takeIf { it.size == 2 && it[0].isNotBlank() && it[1].isNotBlank() }?.let { it[0] to it[1] }
    }.toMap()
}

/*
 * Bereinigt und lernt Produktnamen vom Bon.
 *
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

    /** Eingebaute Liste: Bon-Wort (kleingeschrieben) → Zutat. Eigene Korrekturen gehen vor. */
    private val BuiltIn = mapOf(
        "poulet" to "Hühnerbrust",
        "pouletbrust" to "Hühnerbrust",
        "pouletbrüstli" to "Hühnerbrust",
        "poulet brust" to "Hühnerbrust",
        "pouletschenkel" to "Hühnerschenkel",
        "poulet schenkel" to "Hühnerschenkel",
        "pouletflügel" to "Hühnerflügel",
        "poulet flügel" to "Hühnerflügel",
        "gehacktes" to "Hackfleisch",
        "rindsgehacktes" to "Hackfleisch",
        "schweinsgehacktes" to "Hackfleisch",
        "hackfleisch gemischt" to "Hackfleisch",
        "rahm" to "Sahne",
        "vollrahm" to "Sahne",
        "peperoni" to "Paprika",
        "rüebli" to "Karotten",
        "zucchetti" to "Zucchini",
        "randen" to "Rote Bete",
        "nüsslisalat" to "Feldsalat",
        "tomaten passiert" to "Passierte Tomaten",
        "joghurt nature" to "Naturjoghurt",
    )

    /**
     * Zum Vergleichen: klein, ohne Umlaute und Akzente (ü → u, ß → ss), damit Lesefehler der Texterkennung nicht stören.
     *
     * @param text Name oder Schlüssel
     * @return gefalteter Text
     */
    private fun fold(text: String): String =
        java.text.Normalizer.normalize(nameKey(text).replace("ß", "ss"), java.text.Normalizer.Form.NFD).replace(Regex("\\p{M}"), "")

    /**
     * Abstand zweier Wörter (Einfügen, Löschen, Ersetzen), bricht ab, sobald er über [limit] liegt.
     *
     * @param a Wort
     * @param b Wort
     * @param limit größter interessanter Abstand
     * @return Abstand oder limit + 1
     */
    private fun distance(a: String, b: String, limit: Int): Int {
        if (kotlin.math.abs(a.length - b.length) > limit) return limit + 1
        var prev = IntArray(b.length + 1) { it }
        for (i in 1..a.length) {
            val cur = IntArray(b.length + 1).also { it[0] = i }
            for (j in 1..b.length) cur[j] = minOf(prev[j] + 1, cur[j - 1] + 1, prev[j - 1] + if (a[i - 1] == b[j - 1]) 0 else 1)
            prev = cur
        }
        return minOf(prev[b.length], limit + 1)
    }

    /**
     * Passende Regel für einen Namen: erst genau, dann alle Wörter der Regel im Namen, dann Wortanfang („Pouletbrüstli“),
     * zuletzt ähnlich geschrieben (Lesefehler). Längere Regeln gehen vor, eigene Korrekturen vor der eingebauten Liste.
     *
     * @param name Name vom Bon
     * @param rules Regeln (Schlüssel → Zutat)
     * @param fuzzy true = auch ähnliche Schreibweisen
     * @return Zutat oder null
     */
    private fun lookup(name: String, rules: Map<String, String>, fuzzy: Boolean): String? {
        val folded = fold(name)
        val words = folded.split(' ').filter { it.isNotEmpty() }
        val sorted = rules.entries.map { fold(it.key) to it.value }.filter { it.first.isNotEmpty() }.sortedByDescending { it.first.length }
        sorted.firstOrNull { it.first == folded }?.let { return it.second }
        if (!fuzzy) {
            sorted.firstOrNull { (k, _) -> k.split(' ').all { it in words } }?.let { return it.second }
            sorted.firstOrNull { (k, _) -> k.length >= 5 && ' ' !in k && words.any { it.startsWith(k) } }?.let { return it.second }
            return null
        }
        return sorted.firstOrNull { (k, _) ->
            val kw = k.split(' ')
            kw.all { w -> words.any { x -> x == w || (w.length >= 5 && distance(x, w, if (w.length >= 8) 2 else 1) <= (if (w.length >= 8) 2 else 1)) } }
        }?.second
    }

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
     * Zutat für einen bereinigten Bon-Namen: erst gemerkte Korrektur, dann eingebaute Liste (jeweils genau, dann nach Wörtern,
     * dann ähnlich geschrieben), sonst der Name selbst.
     *
     * @param name Name
     * @param learned gemerkte Namenskorrekturen
     * @return Zutatenname
     */
    fun friendlyName(name: String, learned: Map<String, String>): String {
        return lookup(name, learned, false) ?: lookup(name, BuiltIn, false) ?: lookup(name, learned, true) ?: lookup(name, BuiltIn, true) ?: name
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

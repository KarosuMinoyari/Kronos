/*
 * Speicherformat von Vorrat und Rezepten.
 */
package de.oscar.tagesplan.kueche.logik

/** Speicherformat von Vorrat und Rezepten. */
object KitchenCodec {
    fun encodePantry(items: List<Ingredient>) = items.joinToString("\n", transform = ::encodeIngredient)

    fun decodePantry(text: String): List<Ingredient>? = runCatching {
        text.lines().filter { it.isNotBlank() }.map(::decodeIngredient)
    }.getOrNull()

    fun encodeDishes(dishes: List<Dish>) = dishes.joinToString("\n") { d ->
        listOf(d.id, clean(d.name), d.cookMinutes.toString(), d.ingredients.joinToString(";", transform = ::encodeIngredient)).joinToString("\t")
    }

    fun decodeDishes(text: String): List<Dish>? = runCatching {
        text.lines().filter { it.isNotBlank() }.map { line ->
            val f = line.split('\t')
            Dish(f[0], f[1], f.getOrElse(3) { "" }.split(';').filter { it.isNotEmpty() }.map(::decodeIngredient), f[2].toInt())
        }
    }.getOrNull()

    // Speicherformat: eine Zeile pro Eintrag, Felder mit Tab, Zutaten eines Gerichts mit „;“, Teile einer Zutat mit „|“.
    private fun clean(s: String) = s.replace(Regex("[\t\n;|]"), " ").trim()

    // Seit 1.32.0 drei Felder mehr (Stand, Standardsache, Mindestmenge); ältere Einträge haben nur drei und lesen sich weiter.
    private fun encodeIngredient(i: Ingredient): String {
        val base = listOf(clean(i.name), i.amount?.toString().orEmpty(), clean(i.unit)).joinToString("|")
        val extra = listOf(i.stock?.name.orEmpty(), if (i.staple) "1" else "", i.minimum?.toString().orEmpty(), clean(i.category))
        return if (extra.all(String::isEmpty)) base else base + "|" + extra.joinToString("|")
    }

    private fun decodeIngredient(s: String): Ingredient = s.split('|').let {
        Ingredient(
            it[0], it[1].takeIf(String::isNotEmpty)?.toDouble(), it[2],
            stock = it.getOrNull(3)?.takeIf(String::isNotEmpty)?.let(Stock::valueOf),
            staple = it.getOrNull(4) == "1",
            minimum = it.getOrNull(5)?.takeIf(String::isNotEmpty)?.toDouble(),
            category = it.getOrNull(6).orEmpty(),
        )
    }
}

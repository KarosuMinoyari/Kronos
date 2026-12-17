/*
 * Netzabfrage bei Open Food Facts, nur auf Knopfdruck.
 */
package de.oscar.tagesplan.kueche.daten

import de.oscar.tagesplan.kueche.logik.Facts
import de.oscar.tagesplan.kueche.logik.OffHit
import de.oscar.tagesplan.kueche.logik.OffResults.parseOffHits
import de.oscar.tagesplan.kueche.logik.OffResults.parseOnlineFacts
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/**
 * Das einzige Netz der Küche (seit 1.43.0, nur auf Knopfdruck): sucht bei Open Food Facts nach dem Namen eines Gerichts.
 * Gesendet wird nur der Suchbegriff, keine Kennung, kein Konto.
 */
object OnlineFacts {
    /**
     * null = kein Netz oder Dienst nicht erreichbar.
     *
     * @param name Name
     * @return Antworttext oder null
     */
    private fun fetch(name: String): String? = runCatching {
        val q = URLEncoder.encode(name.trim(), "UTF-8")
        // Offizieller Suchdienst; die alte Adresse cgi/search.pl verlangt inzwischen ein Konto.
        val url = URL("https://search.openfoodfacts.org/search?q=$q&page_size=20&langs=de&fields=product_name,brands,serving_size,serving_quantity,nutriments")
        val c = url.openConnection() as HttpURLConnection
        try {
            c.connectTimeout = 10_000
            c.readTimeout = 15_000
            c.setRequestProperty("User-Agent", "Kronos-Android")
            if (c.responseCode != 200) null else c.inputStream.bufferedReader().use { it.readText() }
        } finally {
            c.disconnect()
        }
    }.getOrNull()

    /**
     * Sucht Treffer zu einem Gericht.
     *
     * @param name Name
     * @return Treffer, leer = nichts, null = kein Netz
     */
    suspend fun search(name: String): List<OffHit>? = withContext(Dispatchers.IO) { fetch(name)?.let(::parseOffHits) }

    /**
     * Schätzt Nährwerte aus dem Mittel der Treffer.
     *
     * @param name Name
     * @param grams Menge in Gramm
     * @return Werte oder null
     */
    suspend fun estimate(name: String, grams: Double?): Facts? = withContext(Dispatchers.IO) { fetch(name)?.let { parseOnlineFacts(it, grams) } }
}

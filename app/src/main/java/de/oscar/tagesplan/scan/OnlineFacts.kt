package de.oscar.tagesplan.scan

import de.oscar.tagesplan.logic.Facts
import de.oscar.tagesplan.logic.parseOnlineFacts
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.net.HttpURLConnection
import java.net.URL
import java.net.URLEncoder

/**
 * Das einzige Netz der Küche (seit 1.43.0, nur auf Knopfdruck): fragt Open Food Facts nach dem Namen eines Gerichts.
 * Gesendet wird nur der Suchbegriff, keine Kennung, kein Konto.
 */
object OnlineFacts {
    suspend fun estimate(name: String, grams: Double?): Facts? = withContext(Dispatchers.IO) {
        runCatching {
            val q = URLEncoder.encode(name.trim(), "UTF-8")
            val url = URL("https://world.openfoodfacts.org/cgi/search.pl?search_terms=$q&search_simple=1&action=process&json=1&page_size=10&fields=nutriments")
            val c = url.openConnection() as HttpURLConnection
            try {
                c.connectTimeout = 10_000
                c.readTimeout = 15_000
                c.setRequestProperty("User-Agent", "Kronos-Android")
                if (c.responseCode != 200) return@runCatching null
                parseOnlineFacts(c.inputStream.bufferedReader().use { it.readText() }, grams)
            } finally {
                c.disconnect()
            }
        }.getOrNull()
    }
}

/*
 * Liest eine geteilte oder gewählte Datei.
 */
package de.oscar.tagesplan.tagesplan.daten

import android.content.Context
import android.net.Uri
import de.oscar.tagesplan.tagesplan.logik.ShareImport.MAX_IMPORT_BYTES
import de.oscar.tagesplan.tagesplan.logik.ShareImport.importSchemeAllowed
import java.io.ByteArrayOutputStream

/** Liest eine geteilte oder gewählte Datei. */
object ImportReader {
    /**
     * Liest eine lokale Datei (nur content://, nie Netz) höchstens bis knapp über [MAX_IMPORT_BYTES]; so erkennt der
     * Aufrufer eine zu große Datei, ohne sie ganz zu laden. null = nicht erlaubt oder nicht lesbar. Nichts wird gespeichert.
     *
     * @param context Android-Context
     * @param uri Adresse der Datei
     * @return Inhalt oder null
     */
    fun readImport(context: Context, uri: Uri): ByteArray? {
        if (!importSchemeAllowed(uri.scheme)) return null
        return runCatching {
            context.contentResolver.openInputStream(uri)?.use { input ->
                // readNBytes gibt es erst ab Android 13.
                val out = ByteArrayOutputStream()
                val buf = ByteArray(8192)
                while (out.size() <= MAX_IMPORT_BYTES) {
                    val n = input.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
                out.toByteArray()
            }
        }.getOrNull()
    }
}

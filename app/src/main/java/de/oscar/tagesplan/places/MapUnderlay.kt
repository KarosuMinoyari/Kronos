package de.oscar.tagesplan.places

import android.content.Context
import android.database.sqlite.SQLiteDatabase
import android.graphics.BitmapFactory
import android.net.Uri
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File

/**
 * Kartenbild unter der Karte (seit 1.52.0, optional): eine Rasterkarte im MBTiles-Format (SQLite mit PNG/JPG-Kacheln),
 * vom Nutzer gewählt und nach `files/orte/karte.mbtiles` kopiert. Kein Netz: ohne Datei gibt es nur die eingebaute Weltkarte.
 */
class MapUnderlay private constructor(context: Context) : TileSource {
    private val file = File(File(context.filesDir, "orte").apply { mkdirs() }, "karte.mbtiles")
    private val prefs = context.getSharedPreferences("orte", Context.MODE_PRIVATE)
    private var db: SQLiteDatabase? = null
    private val cache = LruCache<Long, ImageBitmap>(96)
    private val missing = HashSet<Long>()

    /** Name aus den Metadaten (oder Dateiname), null = kein Kartenbild. */
    val name: String? get() = prefs.getString("underlayName", null)?.takeIf { file.exists() }

    /** Quellenangabe aus den Metadaten (ohne HTML), wird unten auf der Karte gezeigt. */
    val attribution: String? get() = prefs.getString("underlayAttribution", null)?.takeIf { file.exists() }

    /** Zoomstufen der Datei. */
    override val minZoom: Int get() = prefs.getInt("underlayMin", 0)
    override val maxZoom: Int get() = prefs.getInt("underlayMax", 19)
    override val credit: String get() = attribution ?: name.orEmpty()
    override fun zoomShift(density: Float) = 0.0

    /** Kopieren und prüfen (im Hintergrund aufrufen). Ergebnis: null = ok, sonst Fehlermeldung. Bei Fehler bleibt das alte. */
    @Synchronized
    fun import(context: Context, uri: Uri, fallbackName: String?): String? {
        val tmp = File(file.parentFile, "karte.tmp")
        try {
            context.contentResolver.openInputStream(uri)?.use { inp -> tmp.outputStream().use { inp.copyTo(it) } }
                ?: return "Datei nicht lesbar."
            val info = read(tmp) ?: run { tmp.delete(); return "Keine Rasterkarte im MBTiles-Format (PNG oder JPG)." }
            close()
            file.delete()
            if (!tmp.renameTo(file)) return "Speichern fehlgeschlagen."
            prefs.edit()
                .putString("underlayName", info.name ?: fallbackName ?: "Kartenbild")
                .putInt("underlayMin", info.min)
                .putInt("underlayMax", info.max)
                .putString("underlayAttribution", info.attribution)
                .apply()
            cache.evictAll()
            synchronized(missing) { missing.clear() }
            return null
        } catch (e: Exception) {
            tmp.delete()
            return "Datei nicht lesbar."
        }
    }

    @Synchronized
    fun remove() {
        close()
        file.delete()
        prefs.edit().remove("underlayName").remove("underlayMin").remove("underlayMax").remove("underlayAttribution").apply()
        cache.evictAll()
    }

    /** Kachel aus dem Zwischenspeicher (Zeichnen); null = noch nicht geladen oder nicht vorhanden. */
    override fun cached(z: Int, x: Int, y: Int): ImageBitmap? = cache.get(key(z, x, y))

    /** Schon versucht und nicht da (nicht nochmal laden). */
    override fun isMissing(z: Int, x: Int, y: Int): Boolean = synchronized(missing) { key(z, x, y) in missing }

    /** Kachel laden (im Hintergrund aufrufen). XYZ-Zählung; MBTiles zählt Zeilen von unten (TMS). */
    @Synchronized
    override fun load(z: Int, x: Int, y: Int): ImageBitmap? {
        val k = key(z, x, y)
        cache.get(k)?.let { return it }
        val d = open() ?: return null
        val row = (1 shl z) - 1 - y
        val bytes = runCatching {
            d.rawQuery(
                "SELECT tile_data FROM tiles WHERE zoom_level = ? AND tile_column = ? AND tile_row = ?",
                arrayOf(z.toString(), x.toString(), row.toString()),
            ).use { c -> if (c.moveToFirst()) c.getBlob(0) else null }
        }.getOrNull()
        val image = bytes?.let { BitmapFactory.decodeByteArray(it, 0, it.size)?.asImageBitmap() }
        if (image == null) synchronized(missing) { missing += k } else cache.put(k, image)
        return image
    }

    private fun open(): SQLiteDatabase? {
        db?.let { return it }
        if (!file.exists()) return null
        return runCatching { SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY) }.getOrNull()?.also { db = it }
    }

    private fun close() {
        runCatching { db?.close() }
        db = null
    }

    private class Info(val name: String?, val min: Int, val max: Int, val attribution: String?)

    private fun read(f: File): Info? = runCatching {
        SQLiteDatabase.openDatabase(f.path, null, SQLiteDatabase.OPEN_READONLY).use { d ->
            val meta = HashMap<String, String>()
            runCatching {
                d.rawQuery("SELECT name, value FROM metadata", null).use { c -> while (c.moveToNext()) meta[c.getString(0)] = c.getString(1) }
            }
            // Vektorkarten (pbf) kann die App nicht zeichnen.
            if (meta["format"]?.lowercase()?.let { it != "png" && it != "jpg" && it != "jpeg" && it != "webp" } == true) return null
            val (min, max) = d.rawQuery("SELECT MIN(zoom_level), MAX(zoom_level) FROM tiles", null).use { c ->
                if (c.moveToFirst() && !c.isNull(0)) c.getInt(0) to c.getInt(1) else return null
            }
            val attribution = meta["attribution"]?.replace(Regex("<[^>]*>"), "")?.replace("&copy;", "©")?.trim()?.takeIf { it.isNotEmpty() }
            Info(meta["name"]?.takeIf { it.isNotBlank() }, min, max, attribution)
        }
    }.getOrNull()

    private fun key(z: Int, x: Int, y: Int): Long = tileKey(z, x, y)

    companion object {
        @Volatile private var instance: MapUnderlay? = null

        fun get(context: Context): MapUnderlay =
            instance ?: synchronized(this) { instance ?: MapUnderlay(context.applicationContext).also { instance = it } }
    }
}

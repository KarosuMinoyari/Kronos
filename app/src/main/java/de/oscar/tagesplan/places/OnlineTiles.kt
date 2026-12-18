package de.oscar.tagesplan.places

import android.content.Context
import android.graphics.Bitmap
import android.graphics.BitmapFactory
import android.os.SystemClock
import android.util.LruCache
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.asImageBitmap
import java.io.File
import java.net.HttpURLConnection
import java.net.URL
import kotlin.math.ln
import kotlin.math.max

/**
 * Online-Karte (seit 1.53.0, von Hannes gewünscht; Schalter in Optionen → Karte, Standard aus): Straßenkarte von
 * OpenStreetMap (tile.openstreetmap.org, kein Konto, kein Schlüssel), geladen nur für den Ausschnitt, der gerade auf
 * dem Tab Karte zu sehen ist. Der OSM-Server sieht dabei die IP-Adresse und den Ausschnitt, sonst nichts (keine
 * besuchten Orte, keine Position).
 *
 * Regeln von OSM (operations.osmfoundation.org/policies/tiles): eigener User-Agent, Quellenangabe sichtbar, kein
 * Vorausladen, und schon angesehene Kacheln nicht neu laden. Deshalb ein kleiner Zwischenspeicher im Cache-Ordner
 * (Android darf ihn leeren): jede Kachel 7 Tage, höchstens 30 MB, gelöscht beim Ausschalten.
 */
object OnlineTiles : TileSource {
    private const val PREFS = "orte"
    private const val KEY_ON = "onlineMap"
    private const val RETRY_MS = 30_000L
    private const val MEMORY_BYTES = 24 * 1024 * 1024
    private const val DISK_BYTES = 30L * 1024 * 1024
    private const val FRESH_MS = 7L * 24 * 3600 * 1000

    override val minZoom = 0
    override val maxZoom = 19
    override val credit = "© OpenStreetMap-Mitwirkende"

    /** OSM-Kacheln sind 256 px für Dichte 1; bis Dichte 1,5 genau, darüber gröbere Stufe, größer gezeichnet. */
    override fun zoomShift(density: Float) = max(0.0, ln(density / 1.5) / ln(2.0))

    private var dir: File? = null
    private var userAgent = "KronosTagesplan (Android)"
    private var writes = 0

    private val memory = object : LruCache<Long, ImageBitmap>(MEMORY_BYTES) {
        override fun sizeOf(key: Long, value: ImageBitmap) = value.width * value.height * 2 // RGB_565
    }
    private val missing = HashSet<Long>()
    private val failedAt = HashMap<Long, Long>()

    /** Einmal vor dem Laden: Cache-Ordner und User-Agent mit App-Version. */
    fun init(context: Context) {
        if (dir != null) return
        dir = File(context.cacheDir, "karte").apply { mkdirs() }
        val version = runCatching { context.packageManager.getPackageInfo(context.packageName, 0).versionName }.getOrNull()
        userAgent = "KronosTagesplan/${version ?: "1"} (Android)"
    }

    fun isOn(context: Context) = context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ON, false)

    /** Aus: auch der Zwischenspeicher ist sofort weg. */
    fun setOn(context: Context, on: Boolean) {
        context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ON, on).apply()
        if (!on) {
            memory.evictAll()
            synchronized(this) { File(context.cacheDir, "karte").deleteRecursively() }
        }
    }

    /** Belegter Zwischenspeicher in Byte (für die Anzeige in den Optionen). */
    fun diskBytes(context: Context): Long = File(context.cacheDir, "karte").listFiles()?.sumOf { it.length() } ?: 0L

    override fun cached(z: Int, x: Int, y: Int): ImageBitmap? = memory.get(tileKey(z, x, y))

    override fun isMissing(z: Int, x: Int, y: Int): Boolean = synchronized(this) {
        val k = tileKey(z, x, y)
        k in missing || failedAt[k]?.let { SystemClock.elapsedRealtime() - it < RETRY_MS } == true
    }

    override fun load(z: Int, x: Int, y: Int): ImageBitmap? {
        val k = tileKey(z, x, y)
        memory.get(k)?.let { return it }
        val file = dir?.let { File(it, "$z-$x-$y.png") }
        val age = file?.takeIf { it.exists() }?.let { System.currentTimeMillis() - it.lastModified() }
        // Frisch im Zwischenspeicher: nicht neu laden.
        if (file != null && age != null && age < FRESH_MS) decode(file.readBytesOrNull())?.let { return keep(k, it) }

        val conn = URL("https://tile.openstreetmap.org/$z/$x/$y.png").openConnection() as HttpURLConnection
        return try {
            conn.connectTimeout = 8_000
            conn.readTimeout = 10_000
            conn.setRequestProperty("User-Agent", userAgent)
            if (file != null && age != null) conn.ifModifiedSince = file.lastModified() // abgelaufen: nur nachfragen
            when (val code = conn.responseCode) {
                HttpURLConnection.HTTP_NOT_MODIFIED -> {
                    file?.setLastModified(System.currentTimeMillis())
                    decode(file?.readBytesOrNull())?.let { keep(k, it) }
                }
                HttpURLConnection.HTTP_NOT_FOUND -> {
                    synchronized(this) { missing += k }
                    null
                }
                HttpURLConnection.HTTP_OK -> {
                    val bytes = conn.inputStream.use { it.readBytes() }
                    val image = decode(bytes) ?: throw java.io.IOException("Bild nicht lesbar")
                    if (file != null) store(file, bytes)
                    synchronized(this) { failedAt.remove(k) }
                    keep(k, image)
                }
                else -> throw java.io.IOException("HTTP $code")
            }
        } catch (e: Exception) {
            // Kein Netz o. Ä.: alte Kachel, falls da; sonst die eingebaute Weltkarte. Neuer Versuch nach 30 s.
            synchronized(this) { failedAt[k] = SystemClock.elapsedRealtime() }
            decode(file?.readBytesOrNull())?.let { keep(k, it) }
        } finally {
            conn.disconnect()
        }
    }

    private fun keep(k: Long, image: ImageBitmap): ImageBitmap = image.also { memory.put(k, it) }

    private fun decode(bytes: ByteArray?): ImageBitmap? {
        if (bytes == null) return null
        val options = BitmapFactory.Options().apply { inPreferredConfig = Bitmap.Config.RGB_565 }
        return BitmapFactory.decodeByteArray(bytes, 0, bytes.size, options)?.asImageBitmap()
    }

    private fun File.readBytesOrNull(): ByteArray? = runCatching { if (exists()) readBytes() else null }.getOrNull()

    private fun store(file: File, bytes: ByteArray) = synchronized(this) {
        runCatching {
            val tmp = File(file.parentFile, file.name + ".part")
            tmp.writeBytes(bytes)
            if (!tmp.renameTo(file)) tmp.delete()
        }
        // Ab und zu aufräumen: älteste Kacheln weg, bis höchstens 30 MB belegt sind.
        if (++writes % 40 == 0) {
            val files = file.parentFile?.listFiles()?.sortedBy { it.lastModified() } ?: return@synchronized
            var total = files.sumOf { it.length() }
            for (f in files) {
                if (total <= DISK_BYTES) break
                total -= f.length()
                f.delete()
            }
        }
    }
}

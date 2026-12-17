package de.oscar.tagesplan.logic

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.asin
import kotlin.math.atan
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.floor
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sinh
import kotlin.math.sqrt

/*
 * Karte (seit 1.52.0): wo man schon war. Alles lokal, nichts geht ins Netz.
 *
 * Raster: Web-Mercator-Kacheln der Stufe [CELL_LEVEL] (2^18 × 2^18 Zellen), eine Zelle ist am Äquator 153 m breit,
 * in Mitteleuropa (47°) etwa 104 m. Eine Zelle ist ein Long: x und y bitweise verschränkt (Morton-Reihenfolge), dadurch
 * liegen Nachbarn auch als Zahl nah beieinander (kleine Abstände beim Speichern) und die Zelle einer gröberen Stufe ist
 * einfach `key shr (2 · Stufen)`. Herausgezoomt zeigt die Karte gröbere Zellen (Mischung: fein nah, grob von weit weg).
 */

const val CELL_LEVEL = 18

/** Positionen ungenauer als das zählen nicht (Netz-Ortung liegt oft Hunderte Meter daneben). */
const val PLACE_MAX_ACCURACY_M = 60f

/** Zwei Positionen werden verbunden (Zellen dazwischen zählen mit), wenn sie höchstens so weit auseinander liegen … */
const val PLACE_JOIN_MAX_GAP_MS = 10 * 60_000L

/** … und man dafür nicht schneller als das gewesen sein müsste (schneller = Messfehler oder Flug). */
const val PLACE_JOIN_MAX_KMH = 250.0

/** GPS: höchstens alle 15 s, erst nach 30 m Bewegung. */
const val PLACE_GPS_INTERVAL_MS = 15_000L
const val PLACE_GPS_MIN_DISTANCE_M = 30f

/** Still (GPS aus, Bewegungssensor wartet): so lange innerhalb dieses Umkreises. */
const val PLACE_STILL_MS = 4 * 60_000L
const val PLACE_STILL_RADIUS_M = 75.0

/** GPS findet nichts (drinnen): nach dieser Zeit aus und auf Bewegung warten. */
const val PLACE_NO_FIX_MS = 2 * 60_000L

/** Ohne Bewegungssensor: so lange Pause, dann GPS wieder versuchen. */
const val PLACE_RETRY_MS = 10 * 60_000L

/** Herausgezoomt: eine Zelle ist mindestens so groß (dp; sonst gröbere Stufe), damit auch ein einzelner Besuch zu sehen ist. */
const val PLACE_MIN_CELL_DP = 5.0

private const val EARTH_CIRCUMFERENCE_M = 40_075_016.686
private const val EARTH_RADIUS_M = 6_371_008.8
private const val MAX_LAT = 85.05112878

/** Eine Position aus der Ortung. [time] in ms, [accuracy] in m. */
data class Fix(val lat: Double, val lon: Double, val time: Long, val accuracy: Float = 0f)

/** Web Mercator, 0 (180° W) bis 1 (180° O). */
fun mercX(lon: Double): Double = (lon + 180.0) / 360.0

/** Web Mercator, 0 (Norden, 85° N) bis 1 (Süden). */
fun mercY(lat: Double): Double {
    val s = sin(Math.toRadians(lat.coerceIn(-MAX_LAT, MAX_LAT)))
    return 0.5 - ln((1 + s) / (1 - s)) / (4 * PI)
}

fun latOf(mercY: Double): Double = Math.toDegrees(atan(sinh(PI * (1 - 2 * mercY))))

private fun spread(v: Int): Long {
    var x = v.toLong() and 0xFFFFFFFFL
    x = (x or (x shl 16)) and 0x0000FFFF0000FFFFL
    x = (x or (x shl 8)) and 0x00FF00FF00FF00FFL
    x = (x or (x shl 4)) and 0x0F0F0F0F0F0F0F0FL
    x = (x or (x shl 2)) and 0x3333333333333333L
    x = (x or (x shl 1)) and 0x5555555555555555L
    return x
}

private fun squeeze(v: Long): Int {
    var x = v and 0x5555555555555555L
    x = (x or (x ushr 1)) and 0x3333333333333333L
    x = (x or (x ushr 2)) and 0x0F0F0F0F0F0F0F0FL
    x = (x or (x ushr 4)) and 0x00FF00FF00FF00FFL
    x = (x or (x ushr 8)) and 0x0000FFFF0000FFFFL
    x = (x or (x ushr 16)) and 0x00000000FFFFFFFFL
    return x.toInt()
}

/** Zelle aus Spalte und Zeile (beide 0 bis 2^Stufe − 1). */
fun cellKey(x: Int, y: Int): Long = spread(x) or (spread(y) shl 1)
fun cellX(key: Long): Int = squeeze(key)
fun cellY(key: Long): Int = squeeze(key ushr 1)

/** Zelle derselben Stelle auf einer gröberen Stufe. */
fun cellParent(key: Long, fromLevel: Int, toLevel: Int): Long = key ushr (2 * (fromLevel - toLevel))

fun cellOf(lat: Double, lon: Double, level: Int = CELL_LEVEL): Long {
    val n = 1 shl level
    val x = floor(mercX(lon) * n).toInt().coerceIn(0, n - 1)
    val y = floor(mercY(lat) * n).toInt().coerceIn(0, n - 1)
    return cellKey(x, y)
}

/** Entfernung auf der Kugel in Metern. */
fun distanceM(a: Fix, b: Fix): Double {
    val dLat = Math.toRadians(b.lat - a.lat)
    val dLon = Math.toRadians(b.lon - a.lon)
    val h = sin(dLat / 2).let { it * it } + cos(Math.toRadians(a.lat)) * cos(Math.toRadians(b.lat)) * sin(dLon / 2).let { it * it }
    return 2 * EARTH_RADIUS_M * asin(min(1.0, sqrt(h)))
}

/** Zählt die Position? Zu ungenau = nein. */
fun usable(fix: Fix): Boolean = fix.accuracy <= PLACE_MAX_ACCURACY_M && abs(fix.lat) <= 90 && abs(fix.lon) <= 180

/** Darf die Strecke von [prev] nach [fix] als besucht gelten (nicht zu lange her, nicht unmöglich schnell)? */
fun joinable(prev: Fix, fix: Fix): Boolean {
    val dt = fix.time - prev.time
    if (dt <= 0 || dt > PLACE_JOIN_MAX_GAP_MS) return false
    val kmh = distanceM(prev, fix) / 1000.0 / (dt / 3_600_000.0)
    return kmh <= PLACE_JOIN_MAX_KMH
}

/** Zellen, die eine neue Position aufdeckt: ihre eigene und, wenn verbindbar, alle auf der Strecke von [prev]. */
fun cellsFor(prev: Fix?, fix: Fix, level: Int = CELL_LEVEL): Set<Long> {
    if (!usable(fix)) return emptySet()
    if (prev == null || !usable(prev) || !joinable(prev, fix)) return setOf(cellOf(fix.lat, fix.lon, level))
    val n = (1 shl level).toDouble()
    val x0 = mercX(prev.lon) * n
    val y0 = mercY(prev.lat) * n
    val x1 = mercX(fix.lon) * n
    val y1 = mercY(fix.lat) * n
    // Halbe Zelle je Schritt: keine Zelle auf der Strecke wird übersprungen (bis auf Ecken, die nur gestreift werden).
    val steps = max(1, ceil(max(abs(x1 - x0), abs(y1 - y0)) * 2).toInt())
    val max = (1 shl level) - 1
    val out = LinkedHashSet<Long>()
    for (i in 0..steps) {
        val t = i.toDouble() / steps
        val x = floor(x0 + (x1 - x0) * t).toInt().coerceIn(0, max)
        val y = floor(y0 + (y1 - y0) * t).toInt().coerceIn(0, max)
        out += cellKey(x, y)
    }
    return out
}

/**
 * Stillstand: [anchor] ist die Position, an der man zuletzt angekommen ist. Liegt die neue Position im Umkreis, bleibt
 * der Anker, sonst wird sie der neue Anker.
 */
fun nextAnchor(anchor: Fix?, fix: Fix): Fix =
    if (anchor != null && distanceM(anchor, fix) <= PLACE_STILL_RADIUS_M) anchor else fix

/** Seit [PLACE_STILL_MS] im Umkreis des Ankers: GPS darf schlafen. */
fun isStill(anchor: Fix?, fix: Fix): Boolean =
    anchor != null && distanceM(anchor, fix) <= PLACE_STILL_RADIUS_M && fix.time - anchor.time >= PLACE_STILL_MS

/** Alle Zellen auf eine gröbere Stufe, sortiert, ohne Doppelte. */
fun coarseCells(cells: LongArray, fromLevel: Int, toLevel: Int): LongArray {
    if (toLevel >= fromLevel) return cells
    val shift = 2 * (fromLevel - toLevel)
    val out = LongArray(cells.size)
    var n = 0
    // Morton-Reihenfolge bleibt beim Vergröbern erhalten: sortiert rein, sortiert raus.
    for (c in cells) {
        val p = c ushr shift
        if (n == 0 || out[n - 1] != p) out[n++] = p
    }
    return out.copyOf(n)
}

/** Zellstufe für die Anzeige bei [zoom] (Kachelgröße 256 px): so fein wie möglich, aber jede Zelle ≥ [minPx]. */
fun displayLevel(zoom: Double, minPx: Double): Int =
    floor(zoom + 8 - ln(minPx) / ln(2.0)).toInt().coerceIn(0, CELL_LEVEL)

/**
 * Zeilen zum Zeichnen: benachbarte Zellen einer Zeile als ein Rechteck. Sortiert nach y, dann x.
 * Je Lauf: [ys], erste Spalte [x0s], letzte Spalte [x1s].
 */
class CellRuns(val ys: IntArray, val x0s: IntArray, val x1s: IntArray) {
    val size get() = ys.size

    /** Index des ersten Laufs mit y ≥ [y]. */
    fun firstRow(y: Int): Int {
        var lo = 0
        var hi = ys.size
        while (lo < hi) {
            val mid = (lo + hi) ushr 1
            if (ys[mid] < y) lo = mid + 1 else hi = mid
        }
        return lo
    }
}

fun cellRuns(cells: LongArray): CellRuns {
    val xy = LongArray(cells.size) { i -> (cellY(cells[i]).toLong() shl 32) or cellX(cells[i]).toLong() }
    xy.sort()
    val ys = IntArray(xy.size)
    val x0s = IntArray(xy.size)
    val x1s = IntArray(xy.size)
    var n = 0
    for (v in xy) {
        val y = (v ushr 32).toInt()
        val x = v.toInt()
        if (n > 0 && ys[n - 1] == y && x1s[n - 1] == x - 1) x1s[n - 1] = x
        else {
            ys[n] = y; x0s[n] = x; x1s[n] = x; n++
        }
    }
    return CellRuns(ys.copyOf(n), x0s.copyOf(n), x1s.copyOf(n))
}

/** Fläche einer Zelle in km² (Mercator: Seitenlänge schrumpft mit cos(Breite)). */
fun cellAreaKm2(key: Long, level: Int = CELL_LEVEL): Double {
    val n = (1 shl level).toDouble()
    val lat = latOf((cellY(key) + 0.5) / n)
    val side = EARTH_CIRCUMFERENCE_M * cos(Math.toRadians(lat)) / n
    return side * side / 1e6
}

fun areaKm2(cells: LongArray, level: Int = CELL_LEVEL): Double = cells.sumOf { cellAreaKm2(it, level) }

/** Sortierte Zellen zusammenführen (beide sortiert, ohne Doppelte). */
fun mergeCells(a: LongArray, b: LongArray): LongArray {
    val out = LongArray(a.size + b.size)
    var i = 0
    var j = 0
    var n = 0
    while (i < a.size || j < b.size) {
        val v = when {
            j >= b.size -> a[i++]
            i >= a.size -> b[j++]
            a[i] < b[j] -> a[i++]
            a[i] > b[j] -> b[j++]
            else -> { j++; a[i++] }
        }
        if (n == 0 || out[n - 1] != v) out[n++] = v
    }
    return out.copyOf(n)
}

// --- Speicherformat: "KZ1", Anzahl, dann Abstände zur vorigen Zelle als Varint (Morton-sortiert: meist 1–2 Byte je Zelle). ---

private val MAGIC = byteArrayOf('K'.code.toByte(), 'Z'.code.toByte(), '1'.code.toByte())

fun encodeCells(sorted: LongArray): ByteArray {
    val out = java.io.ByteArrayOutputStream(sorted.size * 2 + 8)
    out.write(MAGIC)
    fun varint(v: Long) {
        var x = v
        while (x and 0x7FL.inv() != 0L) {
            out.write(((x and 0x7F) or 0x80).toInt())
            x = x ushr 7
        }
        out.write(x.toInt())
    }
    varint(sorted.size.toLong())
    var prev = 0L
    for (c in sorted) {
        varint(c - prev)
        prev = c
    }
    return out.toByteArray()
}

/** Liest [encodeCells]; Unlesbares → leer (nie Absturz). Ergebnis sortiert. */
fun decodeCells(bytes: ByteArray): LongArray {
    if (bytes.size < MAGIC.size || !MAGIC.indices.all { bytes[it] == MAGIC[it] }) return LongArray(0)
    var pos = MAGIC.size
    fun varint(): Long? {
        var shift = 0
        var v = 0L
        while (pos < bytes.size && shift < 64) {
            val b = bytes[pos++].toInt() and 0xFF
            v = v or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return v
            shift += 7
        }
        return null
    }
    val count = varint()?.takeIf { it in 0..50_000_000 }?.toInt() ?: return LongArray(0)
    val out = LongArray(count)
    var prev = 0L
    for (i in 0 until count) {
        val d = varint() ?: return out.copyOf(i).also { it.sort() }
        prev += d
        out[i] = prev
    }
    return out
}

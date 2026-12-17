package de.oscar.tagesplan.logic

/**
 * Eingebaute Weltkarte (seit 1.52.0): Länderflächen von Natural Earth (gemeinfrei), `res/raw/welt_110m.bin` (grob, für
 * die ganze Welt) und `welt_50m.bin` (feiner, ab Ländergröße). Umgewandelt mit `docs/karte-daten.md`.
 *
 * Format „KWM1“: Anzahl Flächen, je Fläche Anzahl Ringe, je Ring Anzahl Punkte und die Punkte als Abstände zum vorigen
 * (Zickzack-Varint), Koordinaten in Web Mercator × 2^24.
 */
class WorldPolygon(
    /** Je Ring x, y abwechselnd, Web Mercator 0–1. */
    val rings: List<DoubleArray>,
    val minX: Double, val minY: Double, val maxX: Double, val maxY: Double,
)

private const val WORLD_SCALE = (1 shl 24).toDouble()

/** Liest das Format; Unlesbares → leere Liste (die Karte zeigt dann nur die besuchten Zellen). */
fun decodeWorld(bytes: ByteArray): List<WorldPolygon> {
    if (bytes.size < 4 || String(bytes, 0, 4, Charsets.US_ASCII) != "KWM1") return emptyList()
    var pos = 4
    fun varint(): Long {
        var shift = 0
        var v = 0L
        while (pos < bytes.size) {
            val b = bytes[pos++].toInt() and 0xFF
            v = v or ((b and 0x7F).toLong() shl shift)
            if (b and 0x80 == 0) return v
            shift += 7
            if (shift > 63) break
        }
        throw IllegalArgumentException("Ende der Daten")
    }
    fun zigzag(): Long = varint().let { (it ushr 1) xor -(it and 1) }
    return try {
        List(varint().toInt()) {
            var minX = 1.0; var minY = 1.0; var maxX = 0.0; var maxY = 0.0
            val rings = List(varint().toInt()) {
                val n = varint().toInt()
                val xy = DoubleArray(n * 2)
                var x = 0L
                var y = 0L
                for (i in 0 until n) {
                    x += zigzag()
                    y += zigzag()
                    val fx = x / WORLD_SCALE
                    val fy = y / WORLD_SCALE
                    xy[2 * i] = fx
                    xy[2 * i + 1] = fy
                    if (fx < minX) minX = fx
                    if (fx > maxX) maxX = fx
                    if (fy < minY) minY = fy
                    if (fy > maxY) maxY = fy
                }
                xy
            }
            WorldPolygon(rings, minX, minY, maxX, maxY)
        }
    } catch (e: IllegalArgumentException) {
        emptyList()
    }
}

/** Ab diesem Zoom die feinere Karte (darunter reicht die grobe, und es sind viel weniger Punkte). */
const val WORLD_DETAIL_ZOOM = 3.5

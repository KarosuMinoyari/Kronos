package de.oscar.tagesplan.places

import androidx.compose.ui.graphics.ImageBitmap

/** Kartenbild unter der Karte (seit 1.53.0 gemeinsam für Datei und Online-Karte). Zählung XYZ. */
interface TileSource {
    val minZoom: Int
    val maxZoom: Int

    /** Quellenangabe unten auf der Karte. */
    val credit: String

    /** Um so viele Stufen gröbere Kacheln nehmen (und größer zeichnen), damit die Schrift auf dichten Bildschirmen lesbar bleibt. */
    fun zoomShift(density: Float): Double

    fun cached(z: Int, x: Int, y: Int): ImageBitmap?

    /** Gerade nicht zu haben (fehlt in der Datei, oder Laden kürzlich fehlgeschlagen): nicht nochmal anfragen. */
    fun isMissing(z: Int, x: Int, y: Int): Boolean

    /** Laden (im Hintergrund aufrufen). */
    fun load(z: Int, x: Int, y: Int): ImageBitmap?
}

internal fun tileKey(z: Int, x: Int, y: Int): Long = (z.toLong() shl 58) or (x.toLong() shl 29) or y.toLong()

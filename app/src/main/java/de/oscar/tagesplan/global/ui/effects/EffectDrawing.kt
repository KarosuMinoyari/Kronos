/*
 * Gemeinsame Zeichenhilfen der Effekte (Kanten, Ecken, Sprites).
 */
package de.oscar.tagesplan.global.ui.effects

import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.BlendMode
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.ColorFilter
import androidx.compose.ui.graphics.ImageBitmap
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.unit.IntOffset
import androidx.compose.ui.unit.IntSize
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Weiche Maske zur Mitte: innen alles löschen (DstOut), dazwischen Verläufe; an den inneren Ecken ein Kreisverlauf,
 * damit die Grenze rund und ohne Kerben um die Ecken läuft.
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @param rx waagerechte Reichweite in px
 * @param ry senkrechte Reichweite in px
 */
internal fun DrawScope.fadeToCenter(w: Float, h: Float, rx: Float, ry: Float) {
    val erase = Color.Black
    val out = BlendMode.DstOut
    val x0 = rx * FADE_FROM
    val y0 = ry * FADE_FROM
    if (w > 2 * rx && h > 2 * ry) drawRect(erase, Offset(rx, ry), Size(w - 2 * rx, h - 2 * ry), blendMode = out)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, erase), y0, ry), Offset(rx, y0), Size(max(0f, w - 2 * rx), ry - y0), blendMode = out)
    drawRect(Brush.verticalGradient(listOf(erase, Color.Transparent), h - ry, h - y0), Offset(rx, h - ry), Size(max(0f, w - 2 * rx), ry - y0), blendMode = out)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, erase), x0, rx), Offset(x0, ry), Size(rx - x0, max(0f, h - 2 * ry)), blendMode = out)
    drawRect(Brush.horizontalGradient(listOf(erase, Color.Transparent), w - rx, w - x0), Offset(w - rx, ry), Size(rx - x0, max(0f, h - 2 * ry)), blendMode = out)
    val r = min(rx - x0, ry - y0)
    listOf(Offset(rx, ry), Offset(w - rx, ry), Offset(w - rx, h - ry), Offset(rx, h - ry)).forEachIndexed { i, c ->
        val corner = Offset(if (i == 0 || i == 3) 0f else w - rx, if (i < 2) 0f else h - ry)
        drawRect(Brush.radialGradient(listOf(erase, Color.Transparent), c, r), corner, Size(rx, ry), blendMode = out)
    }
}

/**
 * Äußeren Rand einer inneren Schicht weich einblenden: am Rand ganz gelöscht, nach [fade] nach innen unverändert.
 *
 * @param fade Breite des weichen Übergangs in px
 * @param w Breite in px
 * @param h Höhe in px
 */
internal fun DrawScope.softenOuterEdge(fade: Float, w: Float, h: Float) {
    if (fade <= 0f) return
    val erase = Color.Black
    val out = BlendMode.DstOut
    drawRect(Brush.verticalGradient(listOf(erase, Color.Transparent), 0f, fade), size = Size(w, fade), blendMode = out)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, erase), h - fade, h), Offset(0f, h - fade), Size(w, fade), blendMode = out)
    drawRect(Brush.horizontalGradient(listOf(erase, Color.Transparent), 0f, fade), size = Size(fade, h), blendMode = out)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, erase), w - fade, w), Offset(w - fade, 0f), Size(fade, h), blendMode = out)
}

/**
 * Punkt am Rand: [edge] 0 oben, 1 rechts, 2 unten, 3 links (im Uhrzeigersinn); [along] entlang der Kante, [inward] nach innen.
 *
 * @param edge Kante (0 oben, 1 rechts, 2 unten, 3 links)
 * @param along Stelle entlang der Kante in px
 * @param inward Abstand nach innen in px
 * @param w Breite in px
 * @param h Höhe in px
 * @return Koordinaten
 */
internal fun edgePoint(edge: Int, along: Float, inward: Float, w: Float, h: Float) = when (edge) {
    0 -> Offset(along, inward)
    1 -> Offset(w - inward, along)
    2 -> Offset(w - along, h - inward)
    else -> Offset(inward, h - along)
}

/**
 * Länge einer Kante.
 *
 * @param edge Kante (0 oben, 1 rechts, 2 unten, 3 links)
 * @param w Breite in px
 * @param h Höhe in px
 * @return Länge in px
 */
internal fun edgeLength(edge: Int, w: Float, h: Float) = if (edge % 2 == 0) w else h

/**
 * Bogenlänge auf dem Rand, an der [edge] beginnt (im Uhrzeigersinn ab links oben).
 *
 * @param edge Kante (0 oben, 1 rechts, 2 unten, 3 links)
 * @param w Breite in px
 * @param h Höhe in px
 * @return Bogenlänge in px
 */
internal fun edgeStart(edge: Int, w: Float, h: Float) = when (edge) {
    0 -> 0f
    1 -> w
    2 -> w + h
    else -> 2 * w + h
}

/**
 * Kante und Stelle entlang der Kante bei Bogenlänge [s] rundherum (wiederholt sich nach dem Umfang).
 *
 * @param s Bogenlänge auf dem Rand
 * @param w Breite in px
 * @param h Höhe in px
 * @return Kante und Stelle
 */
internal fun borderAt(s: Float, w: Float, h: Float): Pair<Int, Float> {
    val length = 2 * (w + h)
    var p = ((s % length) + length) % length
    for (e in 0..2) {
        val len = edgeLength(e, w, h)
        if (p < len) return e to p
        p -= len
    }
    return 3 to p
}

/**
 * Weicher Randschein an allen vier Kanten, [depth] tief.
 *
 * @param color Farbe
 * @param depth Tiefe in px
 * @param w Breite in px
 * @param h Höhe in px
 * @param blend Mischmodus
 */
internal fun DrawScope.edgeGlow(color: Color, depth: Float, w: Float, h: Float, blend: BlendMode = BlendMode.SrcOver) {
    drawRect(Brush.verticalGradient(listOf(color, Color.Transparent), 0f, depth), size = Size(w, depth), blendMode = blend)
    drawRect(Brush.verticalGradient(listOf(Color.Transparent, color), h - depth, h), Offset(0f, h - depth), Size(w, depth), blendMode = blend)
    drawRect(Brush.horizontalGradient(listOf(color, Color.Transparent), 0f, depth), size = Size(depth, h), blendMode = blend)
    drawRect(Brush.horizontalGradient(listOf(Color.Transparent, color), w - depth, w), Offset(w - depth, 0f), Size(depth, h), blendMode = blend)
}

/**
 * Gehrung je Kante: Trapez von der Kante bis zu den Diagonalen aus den Ecken. Jede Kante zeichnet nur darin, so treffen
 * sich die Kanten an den Ecken sauber auf der Diagonalen (wie ein Bilderrahmen).
 *
 * @param w Breite in px
 * @param h Höhe in px
 * @return ein Pfad je Kante
 */
internal fun miters(w: Float, h: Float): List<Path> {
    val m = min(w, h) / 2
    return (0..3).map { e ->
        val len = edgeLength(e, w, h)
        Path().apply {
            val a = edgePoint(e, -1f, -1f, w, h)
            moveTo(a.x, a.y)
            edgePoint(e, len + 1f, -1f, w, h).let { lineTo(it.x, it.y) }
            edgePoint(e, len - m, m, w, h).let { lineTo(it.x, it.y) }
            edgePoint(e, m, m, w, h).let { lineTo(it.x, it.y) }
            close()
        }
    }
}

/**
 * Ein Bild aus einem waagerechten Sheet mittig um [center] zeichnen, [dw] × [dh] groß.
 *
 * @param sheet Bild mit mehreren Einzelbildern
 * @param frame Kartenrahmen bzw. Bildnummer
 * @param frames Anzahl Einzelbilder
 * @param center Mittelpunkt
 * @param dw Zielbreite in px
 * @param dh Zielhöhe in px
 * @param alpha Deckkraft (0 bis 1)
 * @param tint Einfärbung
 */
internal fun DrawScope.sprite(sheet: ImageBitmap, frame: Int, frames: Int, center: Offset, dw: Float, dh: Float, alpha: Float, tint: ColorFilter?) {
    val fw = sheet.width / frames
    val iw = dw.roundToInt().coerceAtLeast(1)
    val ih = dh.roundToInt().coerceAtLeast(1)
    drawImage(
        sheet, IntOffset(frame * fw, 0), IntSize(fw, sheet.height),
        IntOffset((center.x - iw / 2f).roundToInt(), (center.y - ih / 2f).roundToInt()), IntSize(iw, ih),
        alpha = alpha.coerceIn(0f, 1f), colorFilter = tint, blendMode = BlendMode.Plus,
    )
}

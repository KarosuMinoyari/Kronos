/*
 * Linien-Icons und die Münze.
 */
package de.oscar.tagesplan.global.ui

import androidx.compose.foundation.Canvas
import androidx.compose.foundation.layout.size
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.DrawScope
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.rotate
import androidx.compose.ui.graphics.drawscope.scale
import androidx.compose.ui.graphics.vector.PathParser
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.ui.theme.BlockColors

/** Zwischenspeicher: jeder SVG-Pfad wird nur einmal gelesen */
private val parsed = mutableMapOf<LineIcon, Path>()

/** Türkise Münze: volle Scheibe, dunkler Innenring, eckige Raute als Prägung. */
internal val CoinColor = BlockColors.Teal

/**
 * Schlichte Linien-Icons im 24er-Raster (SVG-Pfade), alle mit gleicher Strichstärke.
 *
 * @property path Pfad
 */
internal enum class LineIcon(val path: String) {
    Home("M3 11 L12 3.5 L21 11 M5.5 9.5 V20.5 H18.5 V9.5 M10 20.5 V14.5 H14 V20.5"),
    Calendar("M3.5 5.5 H20.5 V20.5 H3.5 Z M3.5 10 H20.5 M8 3 V7.5 M16 3 V7.5 M13.5 13.5 H17 V17 H13.5 Z"),
    Scroll(
        "M6 3.5 H18 Q20 3.5 20 5.5 Q20 7.5 18 7.5 H6 Q4 7.5 4 5.5 Q4 3.5 6 3.5 Z M6 7.5 V16.5 M18 7.5 V16.5 " +
            "M6 16.5 H18 Q20 16.5 20 18.5 Q20 20.5 18 20.5 H6 Q4 20.5 4 18.5 Q4 16.5 6 16.5 Z M9 10.5 H15 M9 13.5 H13",
    ),
    Kitchen("M3 10 H21 M5 10 V17.5 Q5 20 7.5 20 H16.5 Q19 20 19 17.5 V10 M10 7.5 H14 M9 3 V5 M12 2.5 V5 M15 3 V5"),
    Shop("M3 9 L5 3.5 H19 L21 9 Z M4.5 9 V20.5 H19.5 V9 M10 20.5 V14.5 H14 V20.5"),
    Gear(
        "M5 12 A7 7 0 1 0 19 12 A7 7 0 1 0 5 12 Z M9 12 A3 3 0 1 0 15 12 A3 3 0 1 0 9 12 Z " +
            "M12 2.5 V5 M12 19 V21.5 M2.5 12 H5 M19 12 H21.5 M5.3 5.3 L7 7 M17 17 L18.7 18.7 M5.3 18.7 L7 17 M17 7 L18.7 5.3",
    ),
    Back("M15 4.5 L7.5 12 L15 19.5"),
    Alarm("M4.5 13 A7.5 7.5 0 1 0 19.5 13 A7.5 7.5 0 1 0 4.5 13 Z M12 9 V13 L14.5 15 M3.5 6 L6.5 3.5 M20.5 6 L17.5 3.5"),
    Lock("M5 10.5 H19 V20.5 H5 Z M8 10.5 V7.5 A4 4 0 0 1 16 7.5 V10.5 M12 14 V17"),
    Graphics("M6 3.5 H20.5 V18 L18 20.5 H3.5 V6 Z M8 8 H16 V16 H8 Z"),
    Moon("M14.5 3.5 A8.5 8.5 0 1 0 20.5 15 A7 7 0 0 1 14.5 3.5 Z"),
    Toggles(
        "M7 3.5 H17 A3.5 3.5 0 0 1 17 10.5 H7 A3.5 3.5 0 0 1 7 3.5 Z M15.25 7 A1.75 1.75 0 1 0 18.75 7 A1.75 1.75 0 1 0 15.25 7 Z " +
            "M7 13.5 H17 A3.5 3.5 0 0 1 17 20.5 H7 A3.5 3.5 0 0 1 7 13.5 Z M5.25 17 A1.75 1.75 0 1 0 8.75 17 A1.75 1.75 0 1 0 5.25 17 Z",
    ),
    Info("M4 4 H20 V20 H4 Z M12 10.5 V16.5 M12 7 V8"),
}

/**
 * Zeichnet ein Linien-Icon.
 *
 * @param icon Symbol
 * @param color Farbe
 * @param size Kantenlänge
 * @param modifier Compose-Modifier
 */
@Composable
internal fun Icon(icon: LineIcon, color: Color, size: Dp = 22.dp, modifier: Modifier = Modifier) {
    val path = remember(icon) { icon.toPath() }
    Canvas(modifier.size(size)) {
        scale(this.size.width / 24f, pivot = Offset.Zero) {
            drawPath(path, color, style = Stroke(width = 1.6f, cap = StrokeCap.Square, join = StrokeJoin.Miter))
        }
    }
}

/**
 * Zeichnet die Münze.
 *
 * @param center Mittelpunkt
 * @param radius Radius in px
 * @param rotation Drehung in Grad
 */
internal fun DrawScope.drawCoin(center: Offset, radius: Float, rotation: Float = 0f) {
    rotate(rotation, center) {
        drawCircle(CoinColor, radius, center)
        drawCircle(Color.Black.copy(alpha = 0.28f), radius * 0.72f, center, style = Stroke(radius * 0.14f))
        val d = radius * 0.32f
        val diamond = Path().apply {
            moveTo(center.x, center.y - d); lineTo(center.x + d, center.y); lineTo(center.x, center.y + d); lineTo(center.x - d, center.y); close()
        }
        drawPath(diamond, Color.Black.copy(alpha = 0.32f))
    }
}

/**
 * Die Münze als Baustein.
 *
 * @param size Kantenlänge
 * @param modifier Compose-Modifier
 * @param rotation Drehung in Grad
 */
@Composable
internal fun Coin(size: Dp, modifier: Modifier = Modifier, rotation: Float = 0f) {
    Canvas(modifier.size(size)) { drawCoin(center, this.size.minDimension / 2f, rotation) }
}

/**
 * Wandelt den SVG-Pfad um (zwischengespeichert).
 *
 * @return Pfad
 */
private fun LineIcon.toPath(): Path = parsed.getOrPut(this) { PathParser().parsePathString(path).toPath() }

/*
 * Geometrie des Nährwert-Netzdiagramms.
 */
/** Netzdiagramm der Nährwerte (seit 1.39.0): reine Geometrie und Status, gezeichnet in ui/NutritionRadar.kt. */
package de.oscar.tagesplan.kueche.logik

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.roundToInt
import kotlin.math.sin

enum class RadarStatus { Low, Medium, Reached }

/** Geometrie des Nährwert-Netzdiagramms. */
object RadarMath {
    const val RADAR_MIN_AXES = 3

    /** Der äußere Rand des Diagramms; mehr wird dort begrenzt. */
    const val RADAR_MAX_SHARE = 1.5

    val RADAR_RINGS = listOf(0.25, 0.5, 0.75, 1.0)

    /** Richtung der Achse [index] von [count] in Bildschirm-Koordinaten: erste oben, im Uhrzeigersinn. */
    fun radarDirection(index: Int, count: Int): Pair<Float, Float> {
        val a = 2 * PI * index / count - PI / 2
        return cos(a).toFloat() to sin(a).toFloat()
    }

    /** Abstand vom Mittelpunkt als Anteil des Radius (Radius = [RADAR_MAX_SHARE]). */
    fun radarReach(share: Double): Float = (share.coerceIn(0.0, RADAR_MAX_SHARE) / RADAR_MAX_SHARE).toFloat()

    fun radarPercent(share: Double): Int = (share * 100).roundToInt()

    /** Nach der angezeigten Prozentzahl: unter 50 rot, unter 100 gelb, sonst grün. */
    fun radarStatus(percent: Int): RadarStatus = when {
        percent < 50 -> RadarStatus.Low
        percent < 100 -> RadarStatus.Medium
        else -> RadarStatus.Reached
    }

    /** Kurzer Name an der Ecke; [narrow] kürzt lange Namen. */
    fun radarLabel(title: String, narrow: Boolean): String {
        val short = title.replace("Vitamin ", "Vit ")
        return if (narrow && short.length > 8) short.take(7) + "." else short
    }

    /**
     * Größter Radius (höchstens [max]), bei dem jede Beschriftung (Breite je Achse in [labelWidths]) außen neben ihrer Ecke
     * noch ganz in [width] passt.
     */
    fun radarRadius(width: Float, labelWidths: List<Float>, gap: Float, max: Float): Float =
        labelWidths.indices.fold(max) { r, i ->
            val x = abs(radarDirection(i, labelWidths.size).first)
            if (x < 0.01f) r else minOf(r, (width / 2 - labelWidths[i] * (1 + x) / 2) / x - gap)
        }.coerceAtLeast(0f)
}

/*
 * Zeiten und Mathematik der Abhak-Animation.
 *
 * Abhak-Animation einer Quest: drei Balken (hell, mittel, dunkel) fahren stark überlappend mit Ease-in-out über die Zeile,
 * der erste verwandelt die Punktezahl in eine Münze, die zum Guthaben fliegt. Gutgeschrieben wird sofort,
 * das hier ist nur die Darstellung.
 */
package de.oscar.tagesplan.global.logik

import kotlin.math.roundToInt

/**
 * Sperre gegen Doppeltippen: ein Antippen pro Eintrag wird gewertet, bis die Animation (bzw. [FX_TAP_LOCK_MS]) vorbei ist.
 */
class TapGate {
    private val busy = mutableSetOf<String>()

    /**
     * true = dieses Antippen zählt; danach gesperrt bis [close].
     *
     * @param id eindeutige ID
     * @return true, wenn das Antippen zählt
     */
    fun tryOpen(id: String): Boolean = busy.add(id)

    /**
     * Gibt den Eintrag wieder frei.
     *
     * @param id eindeutige ID
     */
    fun close(id: String) {
        busy.remove(id)
    }
}

/** Zeiten und Mathematik der Abhak-Animation. */
object QuestFx {
    /** Dauer eines Balkens über die Zeile */
    const val FX_BAR_MS = 480L

    const val FX_BAR_STAGGER_MS = 70L // stark überlappend: Welle statt Abfolge

    /** Ausblenden der Balken am Ende */
    const val FX_FADE_MS = 180L

    /** Ganze Zeilen-Animation: drei überlappende Balken, dann ausblenden (800 ms). */
    const val FX_ROW_MS = 2 * FX_BAR_STAGGER_MS + FX_BAR_MS + FX_FADE_MS

    /** Flug der Münze zum Guthaben */
    const val FX_FLIGHT_MS = 650L

    const val FX_ARRIVE_MS = 420L // Aufleuchten und Wackeln

    /** Hochzählen des Guthabens */
    const val FX_COUNT_MS = 520L

    /** Ohne Bewegung: so lange zählt ein zweiter Tipp nicht (Doppeltippen). */
    const val FX_TAP_LOCK_MS = 400L

    /**
     * Ease-in (kubisch): langsam los, zum Ende hin schneller.
     *
     * @param t Fortschritt bzw. Zeit
     * @return Wert 0 bis 1
     */
    fun easeIn(t: Float): Float = t.coerceIn(0f, 1f).let { it * it * it }

    /**
     * Ease-in-out (kubisch) für die Balken: anziehen, dann sanft auslaufen.
     *
     * @param t Fortschritt bzw. Zeit
     * @return Wert 0 bis 1
     */
    fun easeInOut(t: Float): Float = t.coerceIn(0f, 1f).let { if (it < 0.5f) 4 * it * it * it else 1f - 4 * (1 - it) * (1 - it) * (1 - it) }

    /**
     * Ease-out (kubisch) fürs Zählen: schnell los, sanft ankommen.
     *
     * @param t Fortschritt bzw. Zeit
     * @return Wert 0 bis 1
     */
    fun easeOut(t: Float): Float = 1f - easeIn(1f - t)

    /**
     * Fortschritt 0..1 von Balken [bar] (0, 1, 2) nach [elapsedMs], mit Ease-in-out.
     *
     * @param bar Nummer des Balkens (0 bis 2)
     * @param elapsedMs vergangene Zeit in ms
     * @return Fortschritt 0 bis 1
     */
    fun barProgress(bar: Int, elapsedMs: Long): Float =
        easeInOut((elapsedMs - bar * FX_BAR_STAGGER_MS) / FX_BAR_MS.toFloat())

    /**
     * Deckkraft der Balken: voll, in den letzten [FX_FADE_MS] ausblenden.
     *
     * @param elapsedMs vergangene Zeit in ms
     * @return Deckkraft 0 bis 1
     */
    fun barAlpha(elapsedMs: Long): Float =
        (1f - (elapsedMs - (FX_ROW_MS - FX_FADE_MS)) / FX_FADE_MS.toFloat()).coerceIn(0f, 1f)

    /**
     * Lage der Pfeilspitze in px: läuft von 0 bis über die ganze Breite samt Spitze.
     *
     * @param progress Fortschritt (0 bis 1)
     * @param width Breite
     * @param tip Breite der Pfeilspitze in px
     * @return Lage in px
     */
    fun barTip(progress: Float, width: Float, tip: Float): Float = progress * (width + tip)

    /**
     * Pfeilspitze in Koordinaten der Zeile, wenn der Balken über den ganzen Bildschirm läuft: Start am linken
     * Bildschirmrand ([rowLeft] px links von der Zeile), Ende eine Spitzenbreite hinter dem rechten Rand ([screenWidth]).
     * Bei progress 1 ist der Balken bis zum rechten Rand ganz gefüllt, die Spitze liegt außerhalb.
     * Gleiche Dauer auf jedem Bildschirm und nach dem Drehen, weil die Breiten bei jedem Layout neu gemessen werden.
     *
     * @param progress Fortschritt (0 bis 1)
     * @param rowLeft linker Rand der Zeile in px
     * @param screenWidth Bildschirmbreite in px
     * @param tip Breite der Pfeilspitze in px
     * @return Lage in px
     */
    fun barTipInRow(progress: Float, rowLeft: Float, screenWidth: Float, tip: Float): Float = barTip(progress, screenWidth, tip) - rowLeft

    /**
     * Angezeigtes Guthaben: Punkte, deren Münze noch fliegt, kommen erst bei der Ankunft dazu.
     *
     * @param actual wirklicher Punktestand
     * @param inFlight Punkte, deren Münze noch fliegt
     * @return anzuzeigende Punkte
     */
    fun shownBalance(actual: Int, inFlight: Int): Int = actual - inFlight

    /**
     * Zählt von [from] auf [to]; [fraction] 0..1, mit Ease-out. Endet genau auf [to].
     *
     * @param from Anfang bzw. Ausgangswert
     * @param to Ende bzw. Zielwert
     * @param fraction Anteil (0 bis 1)
     * @return Zwischenstand
     */
    fun countValue(from: Int, to: Int, fraction: Float): Int =
        if (fraction >= 1f) to else from + ((to - from) * easeOut(fraction)).roundToInt()

    /**
     * Flugbahn der Münze: Bogen (quadratische Bézier) über einen Punkt oberhalb des Ziels. Liefert x und y.
     *
     * @param fromX Start x
     * @param fromY Start y
     * @param toX Ziel x
     * @param toY Ziel y
     * @param t Fortschritt bzw. Zeit
     * @param lift Höhe des Bogens
     * @return Punkt auf dem Bogen (x, y)
     */
    fun coinArc(fromX: Float, fromY: Float, toX: Float, toY: Float, t: Float, lift: Float): Pair<Float, Float> {
        val e = easeIn(t).let { (it + t) / 2f } // leicht beschleunigt, aber nicht zu träge am Anfang
        val cx = fromX + (toX - fromX) * 0.25f
        val cy = minOf(fromY, toY) - lift
        val u = 1f - e
        return (u * u * fromX + 2 * u * e * cx + e * e * toX) to (u * u * fromY + 2 * u * e * cy + e * e * toY)
    }
}

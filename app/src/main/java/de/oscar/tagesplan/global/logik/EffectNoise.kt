/*
 * Rauschfunktionen für Wellen und Flammen.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.EffectLook.effectStrength
import kotlin.math.floor
import kotlin.math.roundToInt

/** Rauschfunktionen für Wellen und Flammen. */
object EffectNoise {
    /** Wellenlänge der Wellen in dp, in allen Stufen gleich (1.27.1: 88 dp = doppelt so lang wie 44; seit 1.30.0 weitere 36 %). */
    const val WAVE_LENGTH_DP = 120f

    /** Bis 1.27.0 genutzte Wellenlänge (Stufe 1); Bezug, damit die Wellenberge gleich schnell wandern wie vorher. */
    const val WAVE_LENGTH_OLD_DP = 44f

    /**
     * Glattes Wertrauschen 0..1: gleiche Eingabe = gleicher Wert, stetig (für züngelnde Flammen, wandernde Blitze).
     *
     * @param x Stelle im Muster bzw. x-Koordinate
     * @param seed Startwert, damit der Zufall wiederholbar ist
     * @return Wert 0 bis 1
     */
    fun noise1(x: Float, seed: Int = 0): Float {
        val i = floor(x).toInt()
        val f = x - i
        val s = f * f * (3 - 2 * f)
        val a = hash01(i, seed)
        return a + (hash01(i + 1, seed) - a) * s
    }

    /**
     * Mehrere Rausch-Oktaven überlagert, 0..1.
     *
     * @param x Stelle im Muster bzw. x-Koordinate
     * @param seed Startwert, damit der Zufall wiederholbar ist
     * @return Wert 0 bis 1
     */
    fun fbm(x: Float, seed: Int = 0) = noise1(x, seed) * 0.6f + noise1(x * 2.13f, seed + 7) * 0.3f + noise1(x * 4.37f, seed + 13) * 0.1f

    /**
     * Rauschen, das sich nach [period] nahtlos wiederholt (für Effekte, die rundherum um die Karte laufen: kein Sprung
     * an der Ecke, wo der Rand sich schließt). Im letzten Zehntel wird zum Anfang übergeblendet.
     *
     * @param x Stelle im Muster bzw. x-Koordinate
     * @param period Länge, nach der sich das Muster wiederholt
     * @param seed Startwert, damit der Zufall wiederholbar ist
     * @return Wert 0 bis 1
     */
    fun loopNoise(x: Float, period: Float, seed: Int = 0): Float {
        val p = ((x % period) + period) % period
        val from = period * 0.9f
        if (p < from) return fbm(p, seed)
        val b = (p - from) / (period - from)
        val s = b * b * (3 - 2 * b)
        return fbm(p, seed) * (1 - s) + fbm(p - period, seed) * s
    }

    /**
     * Flammenzungen je Kante: Stufe 1..3 steigert die Dichte (mehr, enger stehende Zungen).
     *
     * @param edgeLength Länge der Kante in px
     * @param tongueWidth Breite einer Flammenzunge in px
     * @param level Stufe (1 bis 3)
     * @return Anzahl Zungen
     */
    fun flameTongues(edgeLength: Float, tongueWidth: Float, level: Int) = maxOf(2, (edgeLength / tongueWidth * effectStrength(level).count).roundToInt())

    /**
     * Ganzzahlige Anzahl Wellenberge rundherum (Kontur schließt sich ohne Naht) für eine Schicht mit Breitenfaktor [factor].
     *
     * @param perimeterDp Umfang in dp
     * @param factor Faktor der Wellenlänge
     * @return Anzahl Wellenberge
     */
    fun waveCount(perimeterDp: Float, factor: Float) = maxOf(4, (perimeterDp / (WAVE_LENGTH_DP * factor)).roundToInt())

    /**
     * Deterministische Pseudo-Zufallszahl.
     *
     * @param i laufende Nummer
     * @param seed Startwert, damit der Zufall wiederholbar ist
     * @return Wert 0 bis 1
     */
    private fun hash01(i: Int, seed: Int): Float {
        var n = i * 374761393 + seed * 668265263
        n = (n xor (n ushr 13)) * 1274126177
        n = n xor (n ushr 16)
        return (n and 0x7fffffff) / 2147483647f
    }
}

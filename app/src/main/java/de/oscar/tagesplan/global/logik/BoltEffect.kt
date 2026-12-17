/*
 * Maße und Puls des Blitz-Effekts.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_MAX_LEVEL
import de.oscar.tagesplan.global.logik.ShopOptions.DefaultFps
import kotlin.math.floor

/** Maße und Puls des Blitz-Effekts. */
object BoltMath {
    /** Mindestens so viele Blitz-Pulse laufen gleichzeitig (seit 1.29.1; zwei = genau gegenüber). */
    const val BOLT_MIN_PULSES = 2

    /** Ausklingen hinter dem Puls seit 1.29.1 doppelt so lang wie vorher (8/12/16 % des Umfangs). */
    const val BOLT_TRAIL_FACTOR = 2f

    /** Blitz-Textur seit 1.29.1 so viel größer (Dicke und Kachellänge); bleibt innerhalb des gedeckelten Randstreifens. */
    const val BOLT_TEXTURE_SCALE = 1.28f

    /** Anteil der Textur-Dicke, der seit 1.34.0 im Bild liegt; der Rest ragt über den Bildschirmrand hinaus. */
    const val BOLT_VISIBLE_SHARE = 0.65f

    /** Bildrate der Blitz-Pulse (seit 1.34.0, die anderen Effekte bleiben bei [EFFECT_FPS]). */
    const val BOLT_FPS = 45

    /** Höchste Bildrate der übrigen Effekte. */
    const val EFFECT_FPS = 30

    /** Wackelbilder pro Sekunde (jedes hält drei Bilder lang). */
    const val BOLT_WOBBLE_FPS = 15

    /** Scheiben je Kachel: feiner = weichere Pulsbewegung (bis 1.33.0 sechs). */
    const val BOLT_SLICES = 12

    /** Bahnen des Blitz-Sheets, deren Enden auf gleicher Höhe liegen (nahtlose Übergänge; die mittlere passt nicht). */
    val BOLT_JOIN_ROWS = listOf(0, 2)

    /** Deckkraft des Leuchtens (breiter Durchgang in Akzentfarbe) relativ zum Kern; bis 1.29.0 0,75. */
    const val BOLT_GLOW_ALPHA = 1f

    /** Deckkraft des Randscheins am Pulskopf; bis 1.29.0 0,32. */
    const val BOLT_HEAD_GLOW_ALPHA = 0.6f

    /** Radius des Randscheins am Pulskopf relativ zu vorher. */
    const val BOLT_HEAD_GLOW_SCALE = 1.3f

    /** Dauer einer Runde eines Pulses um die ganze Karte in Sekunden. */
    const val BOLT_LAP_SECONDS = 4.5f

    /**
     * Anzahl der Blitz-Pulse je Stufe: 2/3/4, immer mit gleichen Abständen rundherum ([pulseHead]).
     *
     * @param level Stufe (1 bis 3)
     * @return Anzahl Pulse
     */
    fun boltPulses(level: Int) = BOLT_MIN_PULSES + level.coerceIn(1, EFFECT_MAX_LEVEL) - 1

    /**
     * Länge des Pulses (abklingender Schweif) als Anteil des Umfangs je Stufe: 16/24/32 %.
     *
     * @param level Stufe (1 bis 3)
     * @return Anteil des Umfangs
     */
    fun boltTrail(level: Int) = (0.08f + 0.04f * (level.coerceIn(1, EFFECT_MAX_LEVEL) - 1)) * BOLT_TRAIL_FACTOR

    /**
     * Dicke der Blitz-Bahn (heller Kern) in px bei Randstreifen [band].
     *
     * @param level Stufe (1 bis 3)
     * @param band Breite des Randstreifens in px
     * @return Dicke in px
     */
    fun boltThickness(level: Int, band: Float) = band * (0.42f + 0.12f * level.coerceIn(1, EFFECT_MAX_LEVEL)) * BOLT_TEXTURE_SCALE

    /**
     * Mittellinie der Blitz-Bahn vom äußeren Rand: nur [BOLT_VISIBLE_SHARE] der Textur sind im Bild.
     *
     * @param level Stufe (1 bis 3)
     * @param band Breite des Randstreifens in px
     * @return Abstand in px
     */
    fun boltLine(level: Int, band: Float) = boltThickness(level, band) * (BOLT_VISIBLE_SHARE - 0.5f)

    /**
     * Bildrate eines Effekts bei der Einstellung „Flüssigkeit“ [fps]: „Sparsam“ bleibt sparsam.
     *
     * @param effect Sperrbildschirm-Effekt
     * @param fps Bilder pro Sekunde
     * @return Bilder pro Sekunde
     */
    fun effectFps(effect: LockEffect, fps: Int) =
        if (effect == LockEffect.Lightning && fps >= DefaultFps) BOLT_FPS else minOf(fps, EFFECT_FPS)

    /**
     * Lage des Kopfs von Puls [index] (von [count]) auf dem Umfang [perimeter] zur Zeit [t]: zyklisch, gleichmäßig versetzt.
     *
     * @param t Fortschritt bzw. Zeit
     * @param index laufende Nummer (ab 0)
     * @param count Anzahl
     * @param perimeter Umfang der Fläche in px
     * @return Lage auf dem Umfang in px
     */
    fun pulseHead(t: Float, index: Int, count: Int, perimeter: Float): Float {
        val lap = t / BOLT_LAP_SECONDS + index.toFloat() / count
        return (lap - floor(lap)) * perimeter
    }

    /**
     * Sichtbarkeit der Blitz-Textur an Stelle [s] des Umfangs bei Pulskopf [head]: direkt am Kopf schlagartig 1, davor 0,
     * dahinter weich abklingend bis 0 nach [trail]; sonst ganz durchsichtig.
     *
     * @param s Bogenlänge auf dem Rand
     * @param head Lage des Kopfs auf dem Umfang
     * @param trail Länge des Schweifs
     * @param perimeter Umfang der Fläche in px
     * @return Sichtbarkeit von 0 bis 1
     */
    fun pulseAlpha(s: Float, head: Float, trail: Float, perimeter: Float): Float {
        val behind = (((head - s) % perimeter) + perimeter) % perimeter
        if (behind > trail) return 0f
        val k = 1f - behind / trail
        return k * k
    }
}

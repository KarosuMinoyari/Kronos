/*
 * Stärke, Schichten und Tiefe der Effekte je Stufe.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_MAX_LEVEL
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

/*
 * Stärke der Effekte je Upgrade-Stufe (seit 1.24.0): Deckkraft-Faktor, Randtiefe als Anteil der kürzeren Kartenseite,
 * Anzahl-Faktor (Flammenzungen, Funken, Blitzbahnen, Kristalle, Störstreifen). Jede Stufe steigert alle drei.
 */
/**
 * Grundstärke eines Effekts je Stufe.
 *
 * @property alpha Deckkraft (0 bis 1)
 * @property depth Tiefe in px
 * @property count Anzahl-Faktor
 */
data class EffectStrength(val alpha: Float, val depth: Float, val count: Float)

/**
 * Eine Rahmenschicht (seit 1.30.0): [inset] Abstand vom Rand und [size] Tiefe, beide als Anteil der Rahmentiefe
 * ([effectDepth]); [alpha] Deckkraft-Faktor, [speed] Tempo-Faktor, [phase] Zeitversatz in s. Schicht 0 = der bisherige
 * Rahmen; weitere liegen gestaffelt weiter innen, kleiner und durchsichtiger, mit eigenem Tempo und eigener Phase.
 * inset + size ≤ 1: alle Schichten zusammen bleiben innerhalb der gedeckelten Rahmentiefe.
 *
 * @property inset Abstand vom Rand
 * @property size Größe
 * @property alpha Deckkraft (0 bis 1)
 * @property speed Tempo
 * @property phase Phasenversatz der Animation
 */
data class EffectLayer(val inset: Float, val size: Float, val alpha: Float, val speed: Float, val phase: Float)

/** Stärke, Schichten und Tiefe der Effekte je Stufe. */
object EffectLook {
    // Seit 1.27.0 Rahmentiefe 30 % größer (0,09/0,13/0,17 → ×1,3), gedeckelt durch EFFECT_MAX_DEPTH und EFFECT_MAX_REACH.
    val EFFECT_STRENGTHS = listOf(
        EffectStrength(alpha = 0.6f, depth = 0.117f, count = 1f),
        EffectStrength(alpha = 0.8f, depth = 0.169f, count = 1.6f),
        EffectStrength(alpha = 1f, depth = 0.221f, count = 2.3f),
    )

    /** Höchstens so tief (Anteil der kürzeren Seite) reicht der Randstreifen eines Effekts; die Mitte bleibt frei. */
    const val EFFECT_MAX_DEPTH = 0.25f

    /** Obergrenze für jeden Effekt einschließlich Wellen und Flammen (Anteil der kürzeren Seite je Rand). */
    const val EFFECT_MAX_REACH = 0.28f

    /** Wellen und Flammen (rundherum) reichen etwas weiter hinein als der Randstreifen der anderen Effekte. */
    const val FLAME_HEIGHT_FACTOR = 1.25f

    /**
     * Deckkraft von Wellen, Flammen, Frost und Glitch seit 1.27.0 um ein Drittel gesenkt, damit Leiste und Text lesbar
     * bleiben (Stufen steigern weiter, auf niedrigerem Niveau). Blitze sind fast überall durchsichtig und bleiben voll.
     */
    const val EFFECT_SOFT_ALPHA = 0.67f

    /** Flammen seit 1.30.0 noch etwas durchsichtiger (Faktor auf [EFFECT_SOFT_ALPHA]). */
    const val FLAME_ALPHA = 0.8f

    /** Wellen seit 1.30.0 noch etwas durchsichtiger (Faktor auf [EFFECT_SOFT_ALPHA]). */
    const val WAVE_ALPHA = 0.8f

    /** Schichten der Rahmeneffekte von außen nach innen (Abstand, Tiefe, Deckkraft, Tempo, Versatz) */
    val EFFECT_LAYERS = listOf(
        EffectLayer(inset = 0f, size = 1f, alpha = 1f, speed = 1f, phase = 0f),
        EffectLayer(inset = 0.22f, size = 0.62f, alpha = 0.6f, speed = 1.3f, phase = 7.3f),
        EffectLayer(inset = 0.40f, size = 0.45f, alpha = 0.38f, speed = 0.8f, phase = 13.1f),
    )

    /** Weiches Einblenden am äußeren Rand einer inneren Schicht (Anteil der Rahmentiefe), keine harte Kante. */
    const val EFFECT_LAYER_FADE = 0.15f

    /** Abstand der Sanduhr zur Innenkante des Effektrahmens (dp). */
    const val BAR_EFFECT_GAP = 8f

    /**
     * Grundstärke einer Stufe.
     *
     * @param level Stufe (1 bis 3)
     * @return Deckkraft, Tiefe und Anzahl
     */
    fun effectStrength(level: Int) = EFFECT_STRENGTHS[level.coerceIn(1, EFFECT_MAX_LEVEL) - 1]

    /**
     * Deckkraft-Faktor eines Effekts auf [level] (zentral: Stufe × Dämpfung je Effekt).
     *
     * @param effect Sperrbildschirm-Effekt
     * @param level Stufe (1 bis 3)
     * @return Deckkraft 0 bis 1
     */
    fun effectAlpha(effect: LockEffect, level: Int) = effectStrength(level).alpha * when (effect) {
        LockEffect.Lightning -> 1f
        LockEffect.Flames -> EFFECT_SOFT_ALPHA * FLAME_ALPHA
        LockEffect.Waves -> EFFECT_SOFT_ALPHA * WAVE_ALPHA
        else -> EFFECT_SOFT_ALPHA
    }

    /**
     * Schichten je Stufe: 1/2/3 für Wellen, Flammen und Frost; Blitze (Pulse) und Glitch bleiben einschichtig.
     *
     * @param effect Sperrbildschirm-Effekt
     * @param level Stufe (1 bis 3)
     * @return Schichten von außen nach innen
     */
    fun effectLayers(effect: LockEffect, level: Int): List<EffectLayer> =
        if (effect == LockEffect.Lightning || effect == LockEffect.Glitch) EFFECT_LAYERS.take(1)
        else EFFECT_LAYERS.take(level.coerceIn(1, EFFECT_MAX_LEVEL))

    /**
     * Randstreifen in px für eine Karte von [w] × [h]: folgt der kürzeren Seite, sieht gedreht gleich aus.
     *
     * @param level Stufe (1 bis 3)
     * @param w Breite in px
     * @param h Höhe in px
     * @return Breite in px
     */
    fun effectBand(level: Int, w: Float, h: Float) = min(w, h) * min(effectStrength(level).depth, EFFECT_MAX_DEPTH)

    /**
     * Höhe von Wellen und Flammen.
     *
     * @param level Stufe (1 bis 3)
     * @param w Breite in px
     * @param h Höhe in px
     * @return Höhe in px
     */
    fun flameHeight(level: Int, w: Float, h: Float) = min(effectBand(level, w, h) * FLAME_HEIGHT_FACTOR, min(w, h) * EFFECT_MAX_REACH)

    /**
     * Sichtbare Rahmentiefe eines Effekts (Wellen und Flammen höher als der Randstreifen).
     *
     * @param effect Sperrbildschirm-Effekt
     * @param level Stufe (1 bis 3)
     * @param w Breite in px
     * @param h Höhe in px
     * @return Tiefe in px
     */
    fun effectDepth(effect: LockEffect, level: Int, w: Float, h: Float) =
        if (effect == LockEffect.Waves || effect == LockEffect.Flames) flameHeight(level, w, h) else effectBand(level, w, h)

    /**
     * Abstand der Sanduhr vom Rand ihrer Fläche (alles in dp). Ohne Effekt [base] (alte Lage). Mit Effekt liegt sie ganz
     * innerhalb des Effektrahmens: Rahmentiefe (gemessen vom Bildschirmrand, Bildschirm [w] × [h]) plus [BAR_EFFECT_GAP],
     * abzüglich [inset] (Abstand der Fläche zum Bildschirmrand, sichere Fläche); nie näher am Rand als [base].
     *
     * @param effect Sperrbildschirm-Effekt
     * @param level Stufe (1 bis 3)
     * @param w Breite in px
     * @param h Höhe in px
     * @param inset Abstand vom Rand
     * @param base Grundwert
     * @return Abstand in dp
     */
    fun barInset(effect: LockEffect?, level: Int, w: Float, h: Float, inset: Float, base: Float): Float =
        if (effect == null) base else max(base, effectDepth(effect, level, w, h) + BAR_EFFECT_GAP - inset)

    /**
     * Anzahl der Elemente auf [level] bei [base] Elementen auf Stufe 1.
     *
     * @param base Anzahl auf Stufe 1
     * @param level Stufe (1 bis 3)
     * @return Anzahl auf dieser Stufe
     */
    fun effectCount(base: Int, level: Int) = (base * effectStrength(level).count).roundToInt()
}

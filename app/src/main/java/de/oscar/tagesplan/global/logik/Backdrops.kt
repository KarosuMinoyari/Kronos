/*
 * Stufen und Stärke der Hintergründe.
 *
 * Hintergründe (seit 1.31.0): Kauf bleibt dauerhaft gegen Punkte, die Stufe eines gekauften Hintergrunds folgt der
 * aktuellen Streak (keine Punkte-Upgrades). Reißt die Streak ab, gilt wieder Stufe 1; der Schonfall hält die Streak
 * und damit die Stufe.
 */
package de.oscar.tagesplan.global.logik

/**
 * Deckkraft-, Größen- und Anzahl-Faktor je Stufe (Stufe 1 = Grundwerte in global/ui/Backdrop.kt).
 *
 * @property alpha Deckkraft (0 bis 1)
 * @property size Größe
 * @property count Anzahl-Faktor
 */
data class BackdropStrength(val alpha: Float, val size: Float, val count: Float)

/**
 * Eine Schicht des Hintergrunds: [speed] Tempo-, [size] Größen-, [alpha] Deckkraft-, [count] Anzahl-Faktor, eigene Saat.
 * Schicht 0 = Grundschicht; weitere liegen „weiter hinten“ (langsamer, kleiner, blasser) oder „vorn“ (schneller, größer, zarter).
 *
 * @property speed Tempo
 * @property size Größe
 * @property alpha Deckkraft (0 bis 1)
 * @property count Anzahl-Faktor
 * @property seed Startwert, damit der Zufall wiederholbar ist
 */
data class BackdropLayer(val speed: Float, val size: Float, val alpha: Float, val count: Float, val seed: Int)

/** Stufen und Stärke der Hintergründe. */
object Backdrops {
    /** Ab so vielen Tagen aktueller Streak gilt Stufe 2 bzw. 3. */
    const val BG_LEVEL2_STREAK = 7

    /** Ab diesem Streak gilt Stufe 3 */
    const val BG_LEVEL3_STREAK = 21

    /** Höchste Stufe */
    const val BG_MAX_LEVEL = 3

    /** Faktoren je Stufe (Index 0 = Stufe 1) */
    val BG_STRENGTHS = listOf(
        BackdropStrength(alpha = 1f, size = 1f, count = 1f),
        BackdropStrength(alpha = 1.2f, size = 1.3f, count = 1.4f),
        BackdropStrength(alpha = 1.4f, size = 1.6f, count = 1.8f),
    )

    /** Zusatzschichten je Stufe: weiter hinten langsamer und blasser, vorn schneller und zarter */
    val BG_LAYERS = listOf(
        BackdropLayer(speed = 1f, size = 1f, alpha = 1f, count = 1f, seed = 7),
        BackdropLayer(speed = 0.55f, size = 0.65f, alpha = 0.7f, count = 1.3f, seed = 19),
        BackdropLayer(speed = 1.6f, size = 1.4f, alpha = 0.55f, count = 0.5f, seed = 31),
    )

    /**
     * Grund-Deckkraft der Hintergründe seit 1.31.0 (vorher 0,05–0,25: auf dem fast schwarzen Grund kaum zu sehen).
     * Höchstens [BG_MAX_ALPHA], damit Text lesbar bleibt.
     */
    const val BG_GLOW_ALPHA = 0.16f

    /** Grund-Deckkraft Regen */
    const val BG_RAIN_ALPHA = 0.22f

    /** Grund-Deckkraft Partikel */
    const val BG_PARTICLE_ALPHA = 0.38f

    /** Grund-Deckkraft der Rasterpunkte */
    const val BG_GRID_ALPHA = 0.12f

    /** Deckkraft im wandernden Streifen des Rasters */
    const val BG_GRID_BAND_ALPHA = 0.38f

    /** Grund-Deckkraft Aurora */
    const val BG_AURORA_ALPHA = 0.2f

    /** Obergrenze nach allen Faktoren, damit Text lesbar bleibt */
    const val BG_MAX_ALPHA = 0.55f

    /** So weit muss in der Stufen-Vorschau gewischt werden (dp), damit die Stufe wechselt. */
    const val BG_PREVIEW_SWIPE_DP = 40f

    /**
     * Stufe der Hintergründe bei aktueller Streak [streak].
     *
     * @param streak aktueller Streak in Tagen
     * @return Stufe 1 bis 3
     */
    fun backgroundLevel(streak: Int) = when {
        streak >= BG_LEVEL3_STREAK -> 3
        streak >= BG_LEVEL2_STREAK -> 2
        else -> 1
    }

    /**
     * Ab welcher Streak Stufe [level] gilt (Stufe 1: sofort ab Kauf).
     *
     * @param level Stufe (1 bis 3)
     * @return nötige Streak in Tagen
     */
    fun backgroundLevelStreak(level: Int) = when (level.coerceIn(1, BG_MAX_LEVEL)) {
        3 -> BG_LEVEL3_STREAK
        2 -> BG_LEVEL2_STREAK
        else -> 0
    }

    /**
     * Stufe 1/2/3 = 1/2/3 Schichten.
     *
     * @param level Stufe (1 bis 3)
     * @return Anzahl Schichten
     */
    fun backgroundLayers(level: Int) = level.coerceIn(1, BG_MAX_LEVEL)

    /**
     * Faktoren der Stufe.
     *
     * @param level Stufe (1 bis 3)
     * @return Deckkraft, Größe und Anzahl
     */
    fun backdropStrength(level: Int) = BG_STRENGTHS[level.coerceIn(1, BG_MAX_LEVEL) - 1]

    /**
     * Schichten der Stufe.
     *
     * @param level Stufe (1 bis 3)
     * @return Liste der Schichten
     */
    fun backdropLayers(level: Int) = BG_LAYERS.take(backgroundLayers(level))

    /**
     * Deckkraft einer Grundstärke [base] auf [level] in Schicht [layer], gedeckelt.
     *
     * @param base Grundwert
     * @param level Stufe (1 bis 3)
     * @param layer Schicht
     * @return Deckkraft von 0 bis 1
     */
    fun backdropAlpha(base: Float, level: Int, layer: BackdropLayer) = (base * backdropStrength(level).alpha * layer.alpha).coerceAtMost(BG_MAX_ALPHA)

    /**
     * Stufe nach einem Wisch um [dragDp] (nach links = höhere Stufe), in 1..[BG_MAX_LEVEL]. Nur Ansicht.
     *
     * @param level Stufe (1 bis 3)
     * @param dragDp Wischweg in dp
     * @return neue Stufe
     */
    fun previewLevelAfterSwipe(level: Int, dragDp: Float) = when {
        dragDp <= -BG_PREVIEW_SWIPE_DP -> level + 1
        dragDp >= BG_PREVIEW_SWIPE_DP -> level - 1
        else -> level
    }.coerceIn(1, BG_MAX_LEVEL)
}

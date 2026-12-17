/*
 * Maße der Rahmen-Stufen.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_MAX_LEVEL

/** Maße der Rahmen-Stufen. */
object FrameLevels {
    /*
     * Stufen der Kartenrahmen (seit 1.35.0): wie bei den Effekten gegen Punkte ([upgradePrice], Stufe 1 ab Kauf, dauerhaft).
     * Stufe 1/2/3 = 1/2/3 Rahmen, gestaffelt nach innen.
     */
    const val FRAME_MAX_LEVEL = EFFECT_MAX_LEVEL

    /** Abstand zwischen zwei gestaffelten Rahmen (dp). */
    const val FRAME_RING_GAP_DP = 5f

    /** Deckkraft je Rahmen von außen nach innen, damit der Inhalt lesbar bleibt. */
    val FRAME_RING_ALPHAS = listOf(1f, 0.6f, 0.38f)

    /** Äußerster Rahmen liegt so weit innerhalb der Kante, innere Linie eines Rahmens so weit darin (dp). */
    const val FRAME_EDGE_DP = 3f

    /** Zuschlag für die Linienbreite des innersten Rahmens */
    const val FRAME_INNER_DP = 3.5f

    /** Abstand der Sanduhr zum innersten Rahmen (dp). */
    const val FRAME_BAR_GAP_DP = 4f

    /** Zahlwörter für die Beschriftung der Stufen */
    private val FRAME_WORDS = listOf("ein", "zwei", "drei")

    /**
     * Wie weit die Rahmen auf Stufe [level] nach innen reichen (dp).
     *
     * @param level Stufe (1 bis 3)
     * @return Tiefe in dp
     */
    fun frameDepthDp(level: Int) = FRAME_EDGE_DP + (level.coerceIn(1, FRAME_MAX_LEVEL) - 1) * FRAME_RING_GAP_DP + FRAME_INNER_DP

    /**
     * „Stufe 3: drei Rahmen“.
     *
     * @param level Stufe (1 bis 3)
     * @return Beschriftung
     */
    fun frameLevelLabel(level: Int): String {
        val l = level.coerceIn(1, FRAME_MAX_LEVEL)
        return "Stufe $l: ${FRAME_WORDS[l - 1]} Rahmen"
    }
}

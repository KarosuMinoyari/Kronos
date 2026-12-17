/*
 * Entscheidung beim Loslassen einer Wischgeste.
 */
package de.oscar.tagesplan.global.logik

import kotlin.math.abs
import kotlin.math.sign

/** Entscheidung beim Loslassen einer Wischgeste. */
object SwipeDismiss {
    /** Ab diesem Anteil der Breite schließt die Karte auch ohne Schwung. */
    const val DISMISS_FRACTION = 0.2f

    /**
     * Wohin die Karte beim Loslassen gleitet: -1 links hinaus, 1 rechts hinaus, 0 zurückfedern.
     * Ein schneller Wisch schließt auch bei kleinem Weg; ein schneller Wisch zurück zur Mitte bricht ab.
     *
     * @param offset Verschiebung der Karte in px
     * @param velocity Geschwindigkeit beim Loslassen
     * @param width Breite
     * @param flingVelocity Schwelle für einen schnellen Wisch
     * @return -1, 0 oder 1
     */
    fun swipeTarget(offset: Float, velocity: Float, width: Float, flingVelocity: Float): Int = when {
        abs(velocity) >= flingVelocity ->
            if (offset == 0f || sign(offset) == sign(velocity)) sign(velocity).toInt() else 0
        abs(offset) >= width * DISMISS_FRACTION -> sign(offset).toInt()
        else -> 0
    }
}

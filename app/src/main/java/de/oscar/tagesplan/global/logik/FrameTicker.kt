/*
 * Zeittakt für Animationen mit wählbarer Bildrate.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.BoltMath.BOLT_FPS
import de.oscar.tagesplan.global.logik.ShopOptions.validFps

/** Zeittakt für Animationen mit wählbarer Bildrate. */
object FrameTicker {
    /** Abstand zwischen zwei Bildern in ms bei [fps] Bildern pro Sekunde. */
    fun frameIntervalMs(fps: Int): Long = 1000L / if (fps == BOLT_FPS) fps else validFps(fps)

    /**
     * Nächster geplanter Takt: fester Abstand zum vorigen Plan, damit die Bildrate nicht wegdriftet,
     * auch wenn ein Bild auf das Display warten musste. Nach einem Hänger (Plan schon vorbei) ab jetzt, ohne nachzuholen.
     */
    fun nextTick(planned: Long, now: Long, intervalMs: Long): Long = maxOf(planned + intervalMs, now)
}

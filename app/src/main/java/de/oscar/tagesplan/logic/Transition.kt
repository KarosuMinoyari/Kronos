package de.oscar.tagesplan.logic

import java.time.LocalTime

/** Dauer des weichen Übergangs beim Blockwechsel (Heute und Karte). */
const val SWAP_MS = 520L

/** Rückwärts-Übergang beim Abwählen einer Quest (ohne Münzen). */
const val FX_REVERSE_MS = 360L

/** Fortschritt 0..1 des Blockwechsels nach [elapsedMs], Ease-in-out. */
fun blockSwapProgress(elapsedMs: Long): Float = easeInOut(elapsedMs / SWAP_MS.toFloat())

/**
 * Echter Wechsel statt Öffnen mitten im Block: Der neue Block hat erst vor höchstens einer Minute begonnen.
 * (Kommt die App nach längerer Pause zurück, springt die Anzeige ohne Übergang.)
 */
fun freshSwitch(blockStart: LocalTime, now: LocalTime): Boolean =
    Math.floorMod(minuteOf(now) - minuteOf(blockStart), DAY_MINUTES) <= 1

/** Zwischenwert für Übergänge. */
fun mix(from: Float, to: Float, t: Float): Float = from + (to - from) * t

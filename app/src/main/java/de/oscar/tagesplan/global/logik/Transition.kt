/*
 * Übergänge beim Blockwechsel.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.PlanEditing.DAY_MINUTES
import de.oscar.tagesplan.global.logik.PlanEditing.minuteOf
import de.oscar.tagesplan.global.logik.QuestFx.easeInOut
import java.time.LocalTime

/**
 * Übergänge beim Blockwechsel, minimalistisch wie bei einer Präsentation. Name nie ändern (gespeichert).
 *
 * @property label Beschriftung
 */
enum class SwapStyle(val label: String) {
    Fade("Überblenden"),
    SlideUp("Schieben"),
    Wipe("Wischen"),
    Zoom("Zoom"),
    Circle("Kreis"),
    Stripes("Streifen"),
}

/** Übergänge beim Blockwechsel. */
object Transitions {
    /** Dauer des Übergangs beim Blockwechsel (Heute und Karte). */
    const val SWAP_MS = 560L

    /** Rückwärts-Übergang beim Abwählen einer Quest (ohne Münzen). */
    const val FX_REVERSE_MS = 360L

    /**
     * Fortschritt 0..1 des Blockwechsels nach [elapsedMs], Ease-in-out.
     *
     * @param elapsedMs vergangene Zeit in ms
     * @return Fortschritt 0 bis 1
     */
    fun blockSwapProgress(elapsedMs: Long): Float = easeInOut(elapsedMs / SWAP_MS.toFloat())

    /**
     * Echter Wechsel statt Öffnen mitten im Block: Der neue Block hat erst vor höchstens einer Minute begonnen.
     * (Kommt die App nach längerer Pause zurück, springt die Anzeige ohne Übergang.)
     *
     * @param blockStart Beginn des Blocks
     * @param now aktueller Zeitpunkt
     * @return true bei frischem Wechsel
     */
    fun freshSwitch(blockStart: LocalTime, now: LocalTime): Boolean =
        Math.floorMod(minuteOf(now) - minuteOf(blockStart), DAY_MINUTES) <= 1

    /**
     * Welcher Übergang für den Wechsel in [title] gilt: eigener Übergang der Phase, sonst der feste aus den Optionen,
     * sonst (Zufall, [fixed] null) einer aus allen, bestimmt durch [seed] (gleicher Wechsel → gleicher Übergang auf Heute und Karte).
     *
     * @param fixed fest gewählter Übergang, null = keiner
     * @param perPhase eigener Übergang je Blockname
     * @param title Titel
     * @param seed Startwert, damit der Zufall wiederholbar ist
     * @return Übergang
     */
    fun pickSwapStyle(fixed: SwapStyle?, perPhase: Map<String, SwapStyle>, title: String, seed: Long): SwapStyle =
        perPhase[title] ?: fixed ?: SwapStyle.entries[Math.floorMod(mixSeed(seed), SwapStyle.entries.size)]

    /**
     * Streifen [i] von [n]: startet leicht versetzt nach dem vorigen, alle sind bei [p] = 1 fertig.
     *
     * @param p Fortschritt (0 bis 1)
     * @param i laufende Nummer
     * @param n Anzahl bzw. Wert
     * @return Fortschritt 0 bis 1 dieses Streifens
     */
    fun stripeProgress(p: Float, i: Int, n: Int): Float {
        val lag = 0.5f
        val start = if (n <= 1) 0f else i * lag / (n - 1)
        return easeInOut(((p - start) / (1f - lag)).coerceIn(0f, 1f))
    }

    /**
     * Eigene Übergänge je Phase als Text: eine Zeile „Name<TAB>Stil“. Unbekanntes wird übersprungen.
     *
     * @param map Übergang je Blockname
     * @return Speichertext
     */
    fun encodePerPhase(map: Map<String, SwapStyle>): String =
        map.entries.joinToString("\n") { "${it.key.replace('\t', ' ').replace('\n', ' ')}\t${it.value.name}" }

    /**
     * Gegenstück zu [encodePerPhase]; Unbekanntes fällt weg.
     *
     * @param text Text, null = keiner
     * @return Übergang je Blockname
     */
    fun decodePerPhase(text: String?): Map<String, SwapStyle> =
        text.orEmpty().lines().mapNotNull { line ->
            val f = line.split('\t')
            if (f.size != 2) return@mapNotNull null
            SwapStyle.entries.firstOrNull { it.name == f[1] }?.let { f[0] to it }
        }.toMap()

    /**
     * Streut aufeinanderfolgende Werte (Startminute, Tag), damit Zufall nicht reihum läuft.
     *
     * @param seed Startwert, damit der Zufall wiederholbar ist
     * @return gestreuter Wert
     */
    private fun mixSeed(seed: Long): Int {
        var x = seed * -0x61c8864680b583ebL
        x = x xor (x ushr 29)
        return (x xor (x ushr 32)).toInt()
    }
}

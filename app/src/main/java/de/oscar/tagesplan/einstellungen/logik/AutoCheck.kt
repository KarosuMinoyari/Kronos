/*
 * Regel: höchstens eine automatische Suche je Start.
 */
package de.oscar.tagesplan.einstellungen.logik

/** Was beim App-Start mit der automatischen Update-Suche passiert. */
enum class AutoStep { Skip, NoToken, Check }

/**
 * Höchstens eine automatische Suche pro App-Start: das erste [next] entscheidet, jedes weitere liefert [AutoStep.Skip].
 * Ist der Schalter aus, wird nichts verbraucht (wer ihn später einschaltet, sucht erst beim nächsten Start).
 */
class AutoCheckGate {
    private var used = false

    /**
     * Liest die Antwort von GitHub.
     *
     * @param enabled true = eingeschaltet bzw. bedienbar
     * @param hasToken true = ein Token ist gespeichert
     * @return Release
     */
    fun next(enabled: Boolean, hasToken: Boolean): AutoStep {
        if (!enabled || used) return AutoStep.Skip
        used = true
        return if (hasToken) AutoStep.Check else AutoStep.NoToken
    }
}

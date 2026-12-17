/*
 * Regeln zu Weckton und Lautstärke.
 */
package de.oscar.tagesplan.global.logik

/** Regeln zu Weckton und Lautstärke. */
object AlarmTones {
    /*
     * Lautstärke des App-Weckers in Prozent der System-Alarmlautstärke (Android regelt den Alarm-Kanal, die App nur ihren
     * Anteil daran). Nie unter [MIN_ALARM_VOLUME], damit der Wecker nicht versehentlich stumm ist.
     */
    const val MIN_ALARM_VOLUME = 10

    /** Wecker-Lautstärke in Prozent, wenn nichts eingestellt ist */
    const val DEFAULT_ALARM_VOLUME = 80

    /** Anteil, mit dem das Klingeln leise beginnt */
    const val ALARM_RAMP_START = 0.05f

    /** Dauer bis zur vollen Lautstärke */
    const val ALARM_RAMP_MS = 60_000L

    /**
     * Was nach einer Auswahl gespeichert wird: null = Standard-Weckton des Handys.
     * Die Auswahl „Standard“ (Systemverweis [systemDefault]) wird ebenfalls als null gespeichert, damit sie Änderungen am Handy folgt.
     *
     * @param picked ausgewählter Ton
     * @param systemDefault Standard-Weckton des Handys
     * @return zu speichernder Wert, null = Standard
     */
    fun storedTone(picked: String?, systemDefault: String?): String? =
        picked?.trim()?.takeIf { it.isNotEmpty() && it != systemDefault }

    /**
     * Ton, der wirklich klingelt: der gespeicherte, falls noch lesbar, sonst null (= Standard-Weckton).
     *
     * @param saved gespeicherter Wert
     * @param available prüft, ob etwas verfügbar ist
     * @return spielbarer Ton oder null für den Standard
     */
    fun effectiveTone(saved: String?, available: (String) -> Boolean): String? =
        saved?.takeIf(available)

    /**
     * Gespeicherter oder eingestellter Wert → gültiger Prozentwert (10–100); fehlt er, gilt der Standard 80.
     *
     * @param percent Wert in Prozent
     * @return Prozentwert im gültigen Bereich
     */
    fun alarmVolume(percent: Int?): Int = (percent ?: DEFAULT_ALARM_VOLUME).coerceIn(MIN_ALARM_VOLUME, 100)

    /**
     * Lautstärke des Players nach [elapsedMs]: steigt in einer Minute von 5 % auf den eingestellten Anteil.
     *
     * @param elapsedMs vergangene Zeit in ms
     * @param percent Wert in Prozent
     * @return Lautstärke von 0 bis 1
     */
    fun rampVolume(elapsedMs: Long, percent: Int): Float =
        (ALARM_RAMP_START + elapsedMs / ALARM_RAMP_MS.toFloat()).coerceIn(ALARM_RAMP_START, 1f) * alarmVolume(percent) / 100f

    /**
     * Abspielreihenfolge im Wecker: gewählter Ton, dann die Standard-Töne; der erste abspielbare gewinnt.
     *
     * @param saved gespeicherter Wert
     * @param defaults Ersatztöne
     * @return Töne in Reihenfolge
     */
    fun toneCandidates(saved: String?, defaults: List<String?>): List<String> =
        (listOf(saved) + defaults).filterNotNull().filter { it.isNotBlank() }.distinct()
}

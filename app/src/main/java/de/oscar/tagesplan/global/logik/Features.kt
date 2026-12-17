/*
 * Welche Funktionen abschaltbar sind und wie die Schalter voneinander abhängen (reine Logik, mit Tests).
 * Gespeichert wird über global/daten/FeatureStore; die Tabs dazu stehen in app/AppBars.
 */
package de.oscar.tagesplan.global.logik

/**
 * Abschaltbare Funktionen (Optionen → Funktionen). Heute und Optionen gibt es immer.
 * Aus: Tab und Anzeigen weg, Erinnerungen und Wecker dazu ruhen, gespeicherte Daten bleiben.
 * Die Namen (klein geschrieben) sind Speicherschlüssel: nie umbenennen.
 *
 * @property default Stand ohne gespeicherten Eintrag
 */
enum class Feature(val default: Boolean = true) {
    /** Kalender-Tab samt Baukasten. */
    Calendar,
    /** Quests-Tab mit To-do-Liste, Rating und Streak. */
    Quests,
    /** Küche-Tab, Teller, Schieber, Küchen-Erinnerungen. */
    Kitchen,
    /** Snack-Knopf; gehört zur Küche. */
    Snacks,
    /** Shop-Tab und Upgrades gegen Punkte. */
    Shop,
    /** Alle Wecker und die Schlaf-Wertung. */
    Alarm,
    /** Sperrbildschirm-Karte (wie bisher ohne Eintrag aus). */
    LockCard(default = false),
    /** Nachtuhr und App-Sperre. */
    NightMode,
}

/**
 * Stand aller Schalter.
 *
 * @property off ausgeschaltete Funktionen
 */
data class Features(val off: Set<Feature> = Feature.entries.filterNot { it.default }.toSet()) {
    /**
     * Ob eine Funktion wirkt. Snacks gibt es nur mit Küche.
     *
     * @param f Funktion
     * @return true, wenn eingeschaltet
     */
    fun isOn(f: Feature): Boolean = f !in off && (f != Feature.Snacks || Feature.Kitchen !in off)

    /**
     * Neuer Stand mit einem geänderten Schalter.
     *
     * @param f Funktion
     * @param on true = einschalten
     * @return geänderter Stand
     */
    fun with(f: Feature, on: Boolean) = copy(off = if (on) off - f else off + f)

    /** Der Wecker wiederholt nur bis zum Frühstück, wenn man es abhaken kann (Teller und Schieber gibt es nur mit Küche). */
    val breakfastRepeats: Boolean get() = isOn(Feature.Kitchen)

    /** Baut den Stand aus gespeicherten Werten. */
    companion object {
        /**
         * Stand aus den gespeicherten Schaltern.
         *
         * @param stored liefert den gespeicherten Wert, null = kein Eintrag (dann [Feature.default])
         * @return Stand aller Schalter
         */
        fun of(stored: (Feature) -> Boolean?) = Features(Feature.entries.filterNot { stored(it) ?: it.default }.toSet())
    }
}

package de.oscar.tagesplan.logic

/**
 * Abschaltbare Funktionen (seit 1.45.0, Optionen → Funktionen). Heute und Optionen gibt es immer.
 * Aus: Tab und Anzeigen weg, Erinnerungen und Wecker dazu ruhen, gespeicherte Daten bleiben. [default] gilt ohne Eintrag;
 * Küche und Sperrbildschirm-Karte behalten ihre bisherigen Schalter (Karte Standard aus).
 */
enum class Feature(val default: Boolean = true) {
    Calendar, Quests, Kitchen, Snacks, Shop, Alarm, LockCard(default = false),
    /** Karte der besuchten Orte (seit 1.52.0): braucht den Standort, daher Standard aus. */
    Map(default = false),
}

/** Stand aller Schalter; [isOn] beachtet Abhängigkeiten (Snacks gibt es nur mit Küche). */
data class Features(val off: Set<Feature> = Feature.entries.filterNot { it.default }.toSet()) {
    fun isOn(f: Feature): Boolean = f !in off && (f != Feature.Snacks || Feature.Kitchen !in off)

    fun with(f: Feature, on: Boolean) = copy(off = if (on) off - f else off + f)

    /** Wecker wiederholt nur bis zum Frühstück, wenn man es abhaken kann (Teller und Schieber gibt es nur mit Küche). */
    val breakfastRepeats: Boolean get() = isOn(Feature.Kitchen)

    companion object {
        /** Aus gespeicherten Werten; null (kein Eintrag) = [Feature.default]. */
        fun of(stored: (Feature) -> Boolean?) = Features(Feature.entries.filterNot { stored(it) ?: it.default }.toSet())
    }
}

/** Tabs der unteren Leiste, links nach rechts; [feature] null = immer da. */
enum class AppTab(val feature: Feature?) {
    Heute(null), Kalender(Feature.Calendar), Quests(Feature.Quests), Kueche(Feature.Kitchen), Shop(Feature.Shop), Karte(Feature.Map),
}

fun visibleTabs(features: Features): List<AppTab> = AppTab.entries.filter { t -> t.feature?.let(features::isOn) ?: true }

/** Gewählter Tab nach einer Änderung der Schalter: abgeschaltet → Heute. */
fun keepTab(tab: AppTab, features: Features): AppTab = if (tab in visibleTabs(features)) tab else AppTab.Heute

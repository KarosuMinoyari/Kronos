/*
 * Liest und speichert die Schalter der Funktionen. Was beim Umschalten neu geplant werden muss, macht app/FeatureSwitch.
 */
package de.oscar.tagesplan.global.daten

import android.content.Context
import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.logik.Features
import de.oscar.tagesplan.lock.LockCardService

/**
 * Schalter der Funktionen (SharedPreferences „features“). Küche bleibt „kitchenOn“ in „kitchen“ und die
 * Sperrbildschirm-Karte ihr bisheriger Schalter: je Funktion genau ein gespeicherter Wert.
 *
 * @param context Android-Context
 */
class FeatureStore(context: Context) {
    private val context = context.applicationContext
    private val prefs = context.getSharedPreferences("features", Context.MODE_PRIVATE)
    private val kitchen = context.getSharedPreferences("kitchen", Context.MODE_PRIVATE)
    /** Speicherschlüssel der Funktion (Enum-Namen deshalb nie ändern) */
    private val Feature.key get() = name.lowercase()

    /**
     * Stand aller Schalter.
     *
     * @return Stand
     */
    fun load(): Features = Features.of { f ->
        when (f) {
            Feature.Kitchen -> kitchen.getBoolean("kitchenOn", true)
            Feature.LockCard -> LockCardService.isEnabled(context)
            else -> if (prefs.contains(f.key)) prefs.getBoolean(f.key, f.default) else null
        }
    }

    /**
     * Ob eine Funktion wirkt.
     *
     * @param f Funktion
     * @return true, wenn eingeschaltet
     */
    fun isOn(f: Feature) = load().isOn(f)

    /**
     * Speichert nur den Schalter; Daten der Funktion bleiben unberührt.
     *
     * @param f Funktion
     * @param on true = eingeschaltet
     */
    fun save(f: Feature, on: Boolean) {
        when (f) {
            Feature.Kitchen -> kitchen.edit().putBoolean("kitchenOn", on).apply()
            Feature.LockCard -> LockCardService.setEnabled(context, on) // startet bzw. beendet den Dienst
            else -> prefs.edit().putBoolean(f.key, on).apply()
        }
    }
}

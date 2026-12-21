/*
 * Einstellungen des Nachtmodus.
 */
package de.oscar.tagesplan.nachtmodus.daten

import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.daten.FeatureStore
import android.content.Context
import de.oscar.tagesplan.nachtmodus.logik.NightMode.DEFAULT_CLOCK_FROM
import de.oscar.tagesplan.nachtmodus.logik.NightMode.DEFAULT_LOCK_FROM
import de.oscar.tagesplan.nachtmodus.logik.NightMode
import java.time.LocalTime

/**
 * Nachtmodus: zwei getrennte Schalter und ihre Startzeiten (SharedPreferences „night“). Standard aus.
 *
 * @param context Android-Context
 */
class NightStore(context: Context) {
    private val features = FeatureStore(context)
    private val prefs = context.getSharedPreferences("night", Context.MODE_PRIVATE)

    var clockOn: Boolean
        get() = prefs.getBoolean("clockOn", false)
        set(v) = prefs.edit().putBoolean("clockOn", v).apply()
    var lockOn: Boolean
        get() = prefs.getBoolean("lockOn", false)
        set(v) = prefs.edit().putBoolean("lockOn", v).apply()

    /** Helligkeit der Nachtuhr in Prozent (siehe `NightMode.CLOCK_BRIGHTNESS_STEPS`), Standard 1. */
    var clockBrightness: Int
        get() = prefs.getInt("clockBrightness", NightMode.CLOCK_BRIGHTNESS_STEPS.first()).coerceIn(1, 100)
        set(v) = prefs.edit().putInt("clockBrightness", v).apply()

    /** Nachtuhr wirkt: eigener Schalter und Funktion „Nachtmodus“ an. */
    val clockActive: Boolean get() = clockOn && features.isOn(Feature.NightMode)
    /** App-Sperre wirkt: eigener Schalter und Funktion „Nachtmodus“ an. */
    val lockActive: Boolean get() = lockOn && features.isOn(Feature.NightMode)
    var clockFrom: LocalTime
        get() = prefs.getString("clockFrom", null)?.let(LocalTime::parse) ?: DEFAULT_CLOCK_FROM
        set(v) = prefs.edit().putString("clockFrom", v.toString()).apply()
    var lockFrom: LocalTime
        get() = prefs.getString("lockFrom", null)?.let(LocalTime::parse) ?: DEFAULT_LOCK_FROM
        set(v) = prefs.edit().putString("lockFrom", v.toString()).apply()
}

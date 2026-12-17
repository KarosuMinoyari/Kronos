package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.alarm.RecapReminder
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.logic.Feature
import de.oscar.tagesplan.logic.Features

/**
 * Schalter der Funktionen (seit 1.45.0, SharedPreferences „features“). Küche bleibt `kitchenOn` in „kitchen“,
 * die Sperrbildschirm-Karte ihr Schalter `lockCard`: je Funktion genau ein gespeicherter Wert.
 */
class FeatureStore(context: Context) {
    private val context = context.applicationContext
    private val prefs = context.getSharedPreferences("features", Context.MODE_PRIVATE)
    private val Feature.key get() = name.lowercase()

    fun load(): Features = Features.of { f ->
        when (f) {
            Feature.Kitchen -> KitchenStore(context).kitchenOn
            Feature.LockCard -> LockCardService.isEnabled(context)
            else -> if (prefs.contains(f.key)) prefs.getBoolean(f.key, f.default) else null
        }
    }

    fun isOn(f: Feature) = load().isOn(f)

    /** Speichern und Zeitgesteuertes nachziehen: aus = abbestellt, an = neu geplant. Daten bleiben unberührt. */
    fun set(f: Feature, on: Boolean) {
        when (f) {
            Feature.Kitchen -> KitchenStore(context).kitchenOn = on
            Feature.LockCard -> LockCardService.setEnabled(context, on) // startet bzw. beendet den Dienst
            else -> prefs.edit().putBoolean(f.key, on).apply()
        }
        when (f) {
            Feature.Kitchen -> {
                KitchenReminder.sync(context)
                RecapReminder.sync(context)
                Alarm.sync(context) // Wiederholung bis zum Frühstück gibt es nur mit Küche
            }
            Feature.Alarm -> {
                if (!on) AlarmStore(context).repeatAt = null
                Alarm.sync(context)
                LockCardService.sync(context) // Dienst lief evtl. nur für die Schlaf-Wertung
            }
            Feature.Map -> LockCardService.sync(context) // Aufzeichnung an bzw. aus
            else -> Unit
        }
    }
}

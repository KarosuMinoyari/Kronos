/*
 * Schaltet eine Funktion um und zieht alles Zeitgesteuerte nach. Liegt im Rahmen, weil es mehrere Tabs berührt.
 */
package de.oscar.tagesplan.app

import android.content.Context
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.alarm.RecapReminder
import de.oscar.tagesplan.global.daten.FeatureStore
import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.nachtmodus.logik.NightClock

/**
 * Speichert den Schalter; aus = abbestellt, an = neu geplant.
 *
 * @param context Android-Context
 * @param f Funktion
 * @param on true = eingeschaltet
 */
internal fun switchFeature(context: Context, f: Feature, on: Boolean) {
    FeatureStore(context).save(f, on)
    when (f) {
        Feature.Kitchen -> {
            KitchenReminder.sync(context)
            RecapReminder.sync(context)
            Alarm.sync(context) // Wiederholung bis zum Frühstück gibt es nur mit Küche
        }
        Feature.Alarm -> {
            if (!on) AlarmStore(context).repeatAt = null
            Alarm.sync(context)
            LockCardService.sync(context) // der Dienst lief evtl. nur für die Schlaf-Wertung
        }
        Feature.NightMode -> NightClock.sync(context)
        else -> Unit
    }
}

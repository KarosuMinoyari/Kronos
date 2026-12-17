package de.oscar.tagesplan.places

import android.Manifest
import android.annotation.SuppressLint
import android.content.Context
import android.content.pm.PackageManager
import android.hardware.Sensor
import android.hardware.SensorManager
import android.hardware.TriggerEvent
import android.hardware.TriggerEventListener
import android.location.Location
import android.location.LocationListener
import android.location.LocationManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.data.FeatureStore
import de.oscar.tagesplan.data.PlaceStore
import de.oscar.tagesplan.logic.Feature
import de.oscar.tagesplan.logic.Fix
import de.oscar.tagesplan.logic.PLACE_GPS_INTERVAL_MS
import de.oscar.tagesplan.logic.PLACE_GPS_MIN_DISTANCE_M
import de.oscar.tagesplan.logic.PLACE_NO_FIX_MS
import de.oscar.tagesplan.logic.PLACE_RETRY_MS
import de.oscar.tagesplan.logic.isStill
import de.oscar.tagesplan.logic.nextAnchor

/**
 * Aufzeichnung für die Karte (seit 1.52.0), läuft im Dienst der Sperrbildschirm-Karte ([de.oscar.tagesplan.lock.LockCardService]).
 * Nur GPS und passive Ortung (Positionen, die andere Apps ohnehin anfordern): keine Netz-Ortung, nichts verlässt das Handy.
 *
 * Akku: GPS höchstens alle 15 s und erst nach 30 m. Steht man 4 Min im Umkreis von 75 m oder findet GPS 2 Min nichts
 * (drinnen), geht GPS aus, bis der Bewegungssensor („signifikante Bewegung“, fast stromlos) anschlägt; ohne Sensor
 * nach 10 Min ein neuer Versuch. Passive Positionen kommen immer an und kosten nichts.
 */
class PlaceTracker(context: Context) {
    private val context = context.applicationContext
    private val store = PlaceStore.get(context)
    private val locations = context.getSystemService(LocationManager::class.java)
    private val sensors = context.getSystemService(SensorManager::class.java)
    private val motion: Sensor? = sensors?.getDefaultSensor(Sensor.TYPE_SIGNIFICANT_MOTION)
    private val handler = Handler(Looper.getMainLooper())

    private var running = false
    private var gpsOn = false
    private var anchor: Fix? = null

    private val listener = LocationListener { onLocation(it) }
    private val passiveListener = LocationListener { onLocation(it) }

    private val noFix = Runnable { pauseGps() }
    private val retry = Runnable { resumeGps() }

    private val moved = object : TriggerEventListener() {
        override fun onTrigger(event: TriggerEvent?) {
            handler.post { resumeGps() }
        }
    }

    @SuppressLint("MissingPermission")
    fun start() {
        if (running || !hasFineLocation(context) || locations == null) return
        running = true
        runCatching {
            locations.requestLocationUpdates(LocationManager.PASSIVE_PROVIDER, 0L, 10f, passiveListener, Looper.getMainLooper())
        }
        resumeGps()
    }

    fun stop() {
        if (!running) return
        running = false
        handler.removeCallbacks(noFix)
        handler.removeCallbacks(retry)
        motion?.let { sensors?.cancelTriggerSensor(moved, it) }
        runCatching { locations?.removeUpdates(listener) }
        runCatching { locations?.removeUpdates(passiveListener) }
        gpsOn = false
    }

    @SuppressLint("MissingPermission")
    private fun resumeGps() {
        if (!running || gpsOn || locations == null) return
        handler.removeCallbacks(retry)
        if (!locations.isProviderEnabled(LocationManager.GPS_PROVIDER)) {
            // Standort im System aus: später nochmal schauen, passive Positionen laufen weiter.
            handler.postDelayed(retry, PLACE_RETRY_MS)
            return
        }
        val ok = runCatching {
            locations.requestLocationUpdates(
                LocationManager.GPS_PROVIDER, PLACE_GPS_INTERVAL_MS, PLACE_GPS_MIN_DISTANCE_M, listener, Looper.getMainLooper(),
            )
        }.isSuccess
        if (!ok) return
        gpsOn = true
        anchor = null
        handler.removeCallbacks(noFix)
        handler.postDelayed(noFix, PLACE_NO_FIX_MS)
    }

    private fun pauseGps() {
        if (!gpsOn) return
        runCatching { locations?.removeUpdates(listener) }
        gpsOn = false
        handler.removeCallbacks(noFix)
        val armed = motion != null && sensors?.requestTriggerSensor(moved, motion) == true
        if (!armed) handler.postDelayed(retry, PLACE_RETRY_MS)
    }

    private fun onLocation(location: Location) {
        val fix = Fix(
            location.latitude, location.longitude,
            // Systemzeit statt Ortungszeit: passive Positionen anderer Apps können älter sein, Abstände zählen ab jetzt.
            minOf(location.time.takeIf { it > 0 } ?: System.currentTimeMillis(), System.currentTimeMillis()),
            if (location.hasAccuracy()) location.accuracy else Float.MAX_VALUE,
        )
        store.record(fix)
        if (location.provider != LocationManager.GPS_PROVIDER || !gpsOn) return
        handler.removeCallbacks(noFix)
        handler.postDelayed(noFix, PLACE_NO_FIX_MS)
        val still = isStill(anchor, fix)
        anchor = nextAnchor(anchor, fix)
        if (still) pauseGps()
    }

    companion object {
        fun hasFineLocation(context: Context) =
            ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_FINE_LOCATION) == PackageManager.PERMISSION_GRANTED

        /** „Immer erlauben“: nötig, damit nach einem Neustart (Dienst startet im Hintergrund) aufgezeichnet wird. */
        fun hasBackground(context: Context) =
            Build.VERSION.SDK_INT < 29 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.ACCESS_BACKGROUND_LOCATION) == PackageManager.PERMISSION_GRANTED

        /** Soll aufgezeichnet werden? Funktion an, Schalter an, genaue Standort-Erlaubnis da. */
        fun wanted(context: Context) =
            FeatureStore(context).isOn(Feature.Map) && PlaceStore.get(context).recording && hasFineLocation(context)
    }
}

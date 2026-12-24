/*
 * Plant den Start der Nachtuhr.
 */
package de.oscar.tagesplan.nachtmodus.logik

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.provider.Settings
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.logik.WakeRules.wakeBlock
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.nachtmodus.daten.NightStore
import de.oscar.tagesplan.nachtmodus.logik.NightMode.NIGHT_END_FALLBACK
import de.oscar.tagesplan.nachtmodus.logik.NightMode.inNight
import de.oscar.tagesplan.nachtmodus.logik.NightMode.nextStart
import de.oscar.tagesplan.nachtmodus.ui.NightClockActivity
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId

/**
 * Die Nacht endet zur Aufstehzeit des Tagesplans (wie der Wecker).
 *
 * @param context Android-Context
 * @return Uhrzeit
 */
fun nightEnd(context: Context): LocalTime = wakeBlock(PlanStore(context).load())?.start ?: NIGHT_END_FALLBACK

/** Startet die Nachtuhr zur eingestellten Zeit (eigener Alarm, unabhängig vom Wecker). */
object NightClock {
    /**
     * Baut den PendingIntent der Nachtuhr.
     *
     * @param context Android-Context
     * @return PendingIntent an [NightClockReceiver]
     */
    private fun intent(context: Context) =
        PendingIntent.getBroadcast(context, 0, Intent(context, NightClockReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /**
     * Ob die Uhr jetzt zu sehen sein soll: an, Nacht läuft und Android erlaubt den Start aus dem Hintergrund.
     *
     * @param context Android-Context
     * @return true, wenn die Uhr jetzt kommen soll
     */
    fun due(context: Context): Boolean {
        val store = NightStore(context)
        return store.clockActive && inNight(LocalTime.now(), store.clockFrom, nightEnd(context)) && Settings.canDrawOverlays(context)
    }

    /**
     * Öffnet die Uhr sofort, wenn sie an ist und die Nacht schon läuft (Einschalten nach der Startzeit).
     *
     * @param context Context der sichtbaren App
     */
    fun showNow(context: Context) {
        val store = NightStore(context)
        if (store.clockActive && inNight(LocalTime.now(), store.clockFrom, nightEnd(context))) open(context)
    }

    /**
     * Holt die Uhr wieder nach vorn, wenn sie nachts fehlt (z. B. nach Handy-Gebrauch). Ohne Wirkung, wenn sie schon offen ist.
     *
     * @param context Android-Context
     * @return true, wenn die Uhr offen ist oder geöffnet wurde
     */
    fun restore(context: Context): Boolean {
        if (!due(context)) return false
        if (!NightClockActivity.open) open(context)
        return true
    }

    /**
     * Startet die Uhr-Activity.
     *
     * @param context Android-Context
     */
    private fun open(context: Context) =
        context.startActivity(Intent(context, NightClockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))

    /**
     * Plant den nächsten Start der Nachtuhr neu.
     *
     * @param context Android-Context
     */
    fun sync(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val store = NightStore(context)
        am.cancel(intent(context))
        // Der Dienst bringt die Uhr nach Handy-Gebrauch zurück (beim nächsten Ausschalten des Bildschirms).
        // Aus dem Hintergrund kann Android den Start eines Vordergrunddienstes ablehnen; die Uhr selbst läuft trotzdem.
        runCatching { LockCardService.sync(context) }
        if (!store.clockActive) return
        val at = nextStart(LocalDateTime.now(), store.clockFrom).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Alarm.canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
    }
}

/** Empfängt den Start-Alarm. */
class NightClockReceiver : BroadcastReceiver() {
    /**
     * Öffnet die Uhr und plant die nächste Nacht.
     *
     * @param context Android-Context
     * @param intent auslösender Intent
     */
    override fun onReceive(context: Context, intent: Intent) {
        // Ohne „Über anderen Apps anzeigen“ blockiert Android den Start aus dem Hintergrund.
        if (NightStore(context).clockActive && Settings.canDrawOverlays(context)) {
            context.startActivity(Intent(context, NightClockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        NightClock.sync(context)
    }
}

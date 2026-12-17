/*
 * Vordergrunddienst der Sperrbildschirm-Karte und Empfänger für den Neustart.
 */
package de.oscar.tagesplan.lock

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.ServiceInfo
import android.media.AudioManager
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.Settings
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.MainActivity
import de.oscar.tagesplan.R
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.alarm.EveningReminder
import de.oscar.tagesplan.alarm.KitchenReminder
import de.oscar.tagesplan.alarm.RecapReminder
import de.oscar.tagesplan.alarm.ScreenLog
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanClock.formatRemaining
import de.oscar.tagesplan.global.logik.PlanClock.millisToNextMinute
import de.oscar.tagesplan.global.logik.PlanClock.planStatusAt
import de.oscar.tagesplan.nachtmodus.logik.NightClock
import de.oscar.tagesplan.nachtmodus.ui.NightClockActivity
import java.time.LocalTime

/**
 * Vordergrunddienst: hält eine ruhige Benachrichtigung mit dem aktuellen Block aktuell
 * und öffnet beim Ausschalten des Bildschirms die Sperrbildschirm-Karte (wenn an).
 * Läuft auch, wenn nur der Wecker an ist: protokolliert dann Bildschirm an/aus für die Schlaf-Wertung ([ScreenLog]).
 */
class LockCardService : Service() {
    private val handler = Handler(Looper.getMainLooper())

    private val tick = object : Runnable {
        override fun run() {
            getSystemService(NotificationManager::class.java).notify(NOTIFICATION_ID, buildNotification())
            handler.postDelayed(this, millisToNextMinute(LocalTime.now()))
        }
    }

    private val screenReceiver = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            when (intent.action) {
                Intent.ACTION_SCREEN_OFF -> {
                    ScreenLog.off(context)
                    if (isEnabled(context)) showCard()
                }
                // Im Tiefschlaf pausiert der Handler: beim Einschalten sofort nachziehen.
                Intent.ACTION_SCREEN_ON -> {
                    ScreenLog.on(context)
                    handler.removeCallbacks(tick)
                    tick.run()
                }
            }
        }
    }

    override fun onCreate() {
        super.onCreate()
        val channel = NotificationChannel(CHANNEL_ID, "Kronos", NotificationManager.IMPORTANCE_LOW).apply {
            setShowBadge(false)
            lockscreenVisibility = Notification.VISIBILITY_PUBLIC
        }
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        if (Build.VERSION.SDK_INT >= 34) {
            startForeground(NOTIFICATION_ID, buildNotification(), ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        } else {
            startForeground(NOTIFICATION_ID, buildNotification())
        }
        val filter = IntentFilter().apply {
            addAction(Intent.ACTION_SCREEN_OFF)
            addAction(Intent.ACTION_SCREEN_ON)
        }
        ContextCompat.registerReceiver(this, screenReceiver, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
        if (getSystemService(PowerManager::class.java).isInteractive) ScreenLog.on(this) else ScreenLog.dropOpen(this)
        handler.postDelayed(tick, millisToNextMinute(LocalTime.now()))
    }

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        // Auch Aufruf von refresh(): Plan kann sich geändert haben.
        handler.removeCallbacks(tick)
        tick.run()
        return START_STICKY
    }

    override fun onDestroy() {
        handler.removeCallbacks(tick)
        unregisterReceiver(screenReceiver)
        super.onDestroy()
    }

    override fun onBind(intent: Intent?) = null

    private fun showCard() {
        // Ohne "Über anderen Apps anzeigen" blockiert Android den Start aus dem Hintergrund.
        if (!Settings.canDrawOverlays(this)) return
        // Die Nachtuhr bleibt oben, bis sie weggewischt wird.
        if (NightClockActivity.open) return
        // Nicht über ein laufendes Telefonat legen (Näherungssensor schaltet den Bildschirm aus).
        val mode = getSystemService(AudioManager::class.java).mode
        if (mode == AudioManager.MODE_IN_CALL || mode == AudioManager.MODE_IN_COMMUNICATION || mode == AudioManager.MODE_RINGTONE) return
        startActivity(
            Intent(this, LockCardActivity::class.java)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_ANIMATION),
        )
    }

    private fun buildNotification(): Notification {
        val s = planStatusAt(LocalTime.now(), PlanStore(this).forDay())
        val open = PendingIntent.getActivity(this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        return Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kronos)
            .setContentTitle("${s.current.title} · noch ${formatRemaining(s.remaining)}")
            .setContentText("Danach: ${s.next.title} um ${formatClock(s.next.start)}")
            .setColor(s.current.color.toArgb())
            .setOngoing(true)
            .setShowWhen(false)
            .setOnlyAlertOnce(true)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setContentIntent(open)
            .build()
    }

    companion object {
        private const val CHANNEL_ID = "plan"
        private const val NOTIFICATION_ID = 1
        private const val PREFS = "settings"
        private const val KEY_ENABLED = "lockCard"

        fun isEnabled(context: Context) =
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).getBoolean(KEY_ENABLED, false)

        fun setEnabled(context: Context, enabled: Boolean) {
            context.getSharedPreferences(PREFS, Context.MODE_PRIVATE).edit().putBoolean(KEY_ENABLED, enabled).apply()
            sync(context)
        }

        /** Dienst läuft, solange Karte oder Wecker an ist. */
        fun shouldRun(context: Context) = isEnabled(context) || AlarmStore(context).enabled

        fun sync(context: Context) {
            val intent = Intent(context, LockCardService::class.java)
            if (shouldRun(context)) context.startForegroundService(intent) else context.stopService(intent)
        }

        /** Benachrichtigung sofort neu zeichnen, z. B. nach Änderung des Plans. */
        fun refresh(context: Context) {
            if (shouldRun(context)) context.startForegroundService(Intent(context, LockCardService::class.java))
        }
    }
}

/** Nach Neustart, App-Update oder geänderter Wecker-Erlaubnis: Dienst wieder starten und Wecker neu setzen. */
class BootReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        val ok = intent.action in setOf(
            Intent.ACTION_BOOT_COMPLETED,
            Intent.ACTION_MY_PACKAGE_REPLACED,
            "android.app.action.SCHEDULE_EXACT_ALARM_PERMISSION_STATE_CHANGED",
        )
        if (!ok) return
        if (LockCardService.shouldRun(context)) context.startForegroundService(Intent(context, LockCardService::class.java))
        Alarm.sync(context)
        KitchenReminder.sync(context)
        EveningReminder.sync(context)
        RecapReminder.sync(context)
        NightClock.sync(context)
    }
}

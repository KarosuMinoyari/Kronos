/*
 * Vordergrunddienst, der den Wecker klingeln lässt.
 */
package de.oscar.tagesplan.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.app.Service
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.media.AudioAttributes
import android.media.MediaPlayer
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.os.VibrationEffect
import android.os.Vibrator
import android.os.VibratorManager
import android.provider.Settings
import android.util.Log
import de.oscar.tagesplan.R
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.daten.QuestStore
import de.oscar.tagesplan.global.logik.AlarmTones.ALARM_RAMP_MS
import de.oscar.tagesplan.global.logik.AlarmTones.DEFAULT_ALARM_VOLUME
import de.oscar.tagesplan.global.logik.AlarmTones.alarmVolume
import de.oscar.tagesplan.global.logik.AlarmTones.rampVolume
import de.oscar.tagesplan.global.logik.AlarmTones.toneCandidates
import de.oscar.tagesplan.global.logik.TodoRules.breakfastDone
import de.oscar.tagesplan.global.logik.WakeRules.RING_MINUTES
import de.oscar.tagesplan.global.logik.WakeRules.wakeBlock
import de.oscar.tagesplan.global.logik.WakeRules.wakeTimeOf
import java.time.LocalDateTime
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/**
 * Klingelt: Wecker-Ton über den Alarm-Kanal mit langsam steigender Lautstärke, Vibration,
 * Vollbild-Benachrichtigung zur [AlarmActivity]. Endet mit „Aufstehen“ oder nach [RING_MINUTES]; dann folgt die Wiederholung.
 */
class AlarmService : Service() {
    private val handler = Handler(Looper.getMainLooper())
    private var player: MediaPlayer? = null
    private var vibrator: Vibrator? = null
    private var startedAt = 0L

    private var volumePercent = DEFAULT_ALARM_VOLUME

    private val ramp = object : Runnable {
        /** Hebt die Lautstärke schrittweise an. */
        override fun run() {
            val elapsed = System.currentTimeMillis() - startedAt
            val volume = rampVolume(elapsed, volumePercent)
            player?.setVolume(volume, volume)
            if (elapsed < ALARM_RAMP_MS) handler.postDelayed(this, 1000)
        }
    }
    private val timeout = Runnable { stop(dismissed = false) }

    /**
     * Führt den Befehl des Intents aus: klingeln oder beenden.
     *
     * @param intent auslösender Intent
     * @param flags vom System übergebene Flags
     * @param startId vom System vergebene Start-Nummer
     * @return Start-Modus des Dienstes
     */
    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        when (intent?.action) {
            ACTION_DISMISS -> {
                if (ringingKind.value.countsAsWake()) Alarm.wakeUp(this)
                stop(dismissed = true)
            }
            else -> fire()
        }
        return START_NOT_STICKY
    }

    /** Entscheidet, ob dieser Wecker noch gilt, und beginnt zu klingeln. */
    private fun fire() {
        val store = AlarmStore(this)
        val kind = store.pendingKind
        val skip = when (kind) {
            AlarmKind.Test -> { store.testAt = null; !store.featureOn }
            AlarmKind.Repeat -> !store.wakeActive || !Alarm.repeats(this) || store.morning?.let { breakfastDone(QuestStore(this).load(), it.toLocalDate()) } ?: true
            AlarmKind.Wake -> {
                // Aufsteh-Block aus der Vorlage des Tages, für den der Wecker gesetzt war.
                val date = (store.pendingAt ?: LocalDateTime.now()).toLocalDate()
                val block = wakeBlock(PlanStore(this).templates()(date))
                if (store.wakeActive && block != null) {
                    store.morning = wakeTimeOf(date, block, store.wakeOffset, store.wakeOverride)
                    store.repeatAt = null
                }
                !store.wakeActive || block == null
            }
            AlarmKind.BlockEnd -> !store.napActive
            null -> true
        }
        // Android verlangt den Vordergrund sofort; beim Überspringen ohne Vollbild, damit der Bildschirm nicht angeht.
        startForegroundCompat(kind ?: AlarmKind.Wake, ring = !skip)
        if (skip) {
            if (kind == AlarmKind.Repeat) store.repeatAt = null
            Alarm.sync(this)
            stopSelf()
            return
        }
        if (ringingKind.value != null) return // klingelt schon
        ringingKind.value = kind
        startedAt = System.currentTimeMillis()
        startSound()
        startVibration()
        // Mit „Über anderen Apps anzeigen“ direkt öffnen, sonst übernimmt die Vollbild-Benachrichtigung.
        if (Settings.canDrawOverlays(this)) startActivity(activityIntent(this, kind!!))
        handler.postDelayed(timeout, RING_MINUTES * 60_000)
    }

    /** Öffnet den Weckton und startet den Lautstärke-Anstieg. */
    private fun startSound() {
        volumePercent = AlarmStore(this).volume
        player = openTone(this, looping = true, volume = rampVolume(0, volumePercent))
        if (player == null) Log.w("Kronos", "Kein Wecker-Ton abspielbar, nur Vibration")
        handler.post(ramp)
    }

    /** Startet die Vibration in Schleife. */
    private fun startVibration() {
        vibrator = if (Build.VERSION.SDK_INT >= 31) getSystemService(VibratorManager::class.java).defaultVibrator else @Suppress("DEPRECATION") getSystemService(Vibrator::class.java)
        @Suppress("DEPRECATION")
        vibrator?.vibrate(
            VibrationEffect.createWaveform(longArrayOf(0, 700, 900), 0),
            AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build(),
        )
    }

    /**
     * Beendet Ton, Vibration und Dienst.
     *
     * @param dismissed true = vom Nutzer beendet
     */
    private fun stop(dismissed: Boolean) {
        handler.removeCallbacksAndMessages(null)
        player?.runCatching { stop(); release() }
        player = null
        vibrator?.cancel()
        val kind = ringingKind.value
        ringingKind.value = null
        // Probe und Block-Wecker: keine Wiederholung. Sonst alle SNOOZE_MINUTES wieder, bis Frühstück abgehakt ist.
        if (kind.countsAsWake()) Alarm.planRepeat(this) else Alarm.sync(this)
        if (!dismissed) Log.i("Kronos", "Wecker ohne Antwort beendet, Wiederholung geplant")
        stopForeground(STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    /** Räumt beim Ende des Dienstes auf. */
    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        player?.runCatching { release() }
        vibrator?.cancel()
        ringingKind.value = null
        super.onDestroy()
    }

    /**
     * Der Dienst wird nicht gebunden.
     *
     * @param intent auslösender Intent
     * @return immer null
     */
    override fun onBind(intent: Intent?) = null

    /**
     * Meldet den Dienst mit der passenden Benachrichtigung in den Vordergrund.
     *
     * @param kind Art
     * @param ring true = gerade klingelnd
     */
    private fun startForegroundCompat(kind: AlarmKind, ring: Boolean) {
        val nm = getSystemService(NotificationManager::class.java)
        nm.createNotificationChannel(
            NotificationChannel(CHANNEL_ID, "Wecker", NotificationManager.IMPORTANCE_HIGH).apply {
                setSound(null, null) // Ton spielt der Dienst selbst über den Alarm-Kanal
                enableVibration(false)
                lockscreenVisibility = Notification.VISIBILITY_PUBLIC
            },
        )
        val open = PendingIntent.getActivity(this, 1, activityIntent(this, kind), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
        val dismiss = PendingIntent.getService(this, 2, Intent(this, AlarmService::class.java).setAction(ACTION_DISMISS), PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(this, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kronos)
            .setContentTitle(when (kind) { AlarmKind.Repeat -> "Wecker · Frühstück noch offen"; AlarmKind.BlockEnd -> "Nap-Wecker"; else -> "Wecker · Aufstehen" })
            .setContentText("Tippen öffnet den Wecker.")
            .setCategory(Notification.CATEGORY_ALARM)
            .setVisibility(Notification.VISIBILITY_PUBLIC)
            .setOngoing(true)
            .setContentIntent(open)
            .addAction(Notification.Action.Builder(null, "Aufstehen", dismiss).build())
        if (ring) builder.setFullScreenIntent(open, true)
        val notification = builder.build()
        if (Build.VERSION.SDK_INT >= 34) startForeground(NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_SPECIAL_USE)
        else startForeground(NOTIFICATION_ID, notification)
    }

    /** Konstanten und Aufrufe von außen. */
    companion object {
        private const val CHANNEL_ID = "alarm"
        private const val NOTIFICATION_ID = 2
        private const val ACTION_DISMISS = "dismiss"

        /**
         * Gewählten Weckton über den Alarm-Kanal öffnen und starten; ist er weg oder kaputt, der Standard-Weckton.
         * [volume] 0..1 ist der Anteil an der System-Alarmlautstärke. null = nichts abspielbar.
         *
         * @param context Android-Context
         * @param looping true = in Schleife abspielen
         * @param volume Lautstärke (0 bis 1)
         * @return laufender Player oder null, wenn kein Ton geöffnet werden kann
         */
        fun openTone(context: Context, looping: Boolean, volume: Float): MediaPlayer? {
            val candidates = toneCandidates(
                AlarmStore(context).tone,
                listOf(
                    RingtoneManager.getActualDefaultRingtoneUri(context, RingtoneManager.TYPE_ALARM)?.toString(),
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_ALARM)?.toString(),
                    RingtoneManager.getDefaultUri(RingtoneManager.TYPE_RINGTONE)?.toString(),
                ),
            )
            return candidates.firstNotNullOfOrNull { uri ->
                runCatching {
                    MediaPlayer().apply {
                        runCatching {
                            setAudioAttributes(AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION).build())
                            setDataSource(context, Uri.parse(uri))
                            if (looping) setWakeMode(context, PowerManager.PARTIAL_WAKE_LOCK)
                            isLooping = looping
                            setVolume(volume, volume)
                            prepare()
                            start()
                        }.onFailure { release(); throw it }
                    }
                }.onFailure { Log.w("Kronos", "Wecker-Ton $uri nicht abspielbar", it) }.getOrNull()
            }
        }

        private var sample: MediaPlayer? = null

        /**
         * Probe in der eingestellten Lautstärke (ohne Anstieg), 3 Sekunden; eine neue Probe beendet die vorige.
         *
         * @param context Android-Context
         * @param percent Wert in Prozent
         */
        fun playSample(context: Context, percent: Int) {
            sample?.runCatching { stop(); release() }
            val player = openTone(context.applicationContext, looping = false, volume = alarmVolume(percent) / 100f) ?: return
            sample = player
            Handler(Looper.getMainLooper()).postDelayed({
                if (sample === player) sample = null
                player.runCatching { stop(); release() }
            }, 3000)
        }

        private val ringingKind = MutableStateFlow<AlarmKind?>(null)
        /** Was gerade klingelt (null = nichts); die Activity schließt sich, wenn es endet. */
        val ringing: StateFlow<AlarmKind?> = ringingKind

        /**
         * Stellt einen gerade klingelnden Morgenwecker ab (Frühstück abgehakt); Nap- und Probe-Wecker bleiben.
         *
         * @param context Android-Context
         */
        fun silence(context: Context) {
            if (ringingKind.value.countsAsWake()) context.startService(Intent(context, AlarmService::class.java).setAction(ACTION_DISMISS))
        }

        /**
         * Startet den Dienst zum Klingeln.
         *
         * @param context Android-Context
         */
        fun fire(context: Context) {
            runCatching { context.startForegroundService(Intent(context, AlarmService::class.java)) }
                .onFailure { Log.e("Kronos", "Wecker-Dienst nicht startbar", it) }
        }

        /**
         * Sagt dem Dienst, dass „Aufstehen“ gedrückt wurde.
         *
         * @param context Android-Context
         */
        fun dismiss(context: Context) {
            context.startService(Intent(context, AlarmService::class.java).setAction(ACTION_DISMISS))
        }

        /**
         * Baut den Intent für den Vollbild-Wecker.
         *
         * @param context Android-Context
         * @param kind Art
         * @return Intent auf [AlarmActivity]
         */
        fun activityIntent(context: Context, kind: AlarmKind) =
            Intent(context, AlarmActivity::class.java)
                .putExtra(AlarmActivity.EXTRA_KIND, kind.name)
                .addFlags(Intent.FLAG_ACTIVITY_NEW_TASK or Intent.FLAG_ACTIVITY_NO_USER_ACTION)
    }
}

/**
 * Nur Wecker und Wiederholung zählen als Aufstehen (Punkte, Wiederholung bis Frühstück); Probe und Block-Wecker nicht.
 *
 * @return true für Wecker und Wiederholung
 */
fun AlarmKind?.countsAsWake() = this == AlarmKind.Wake || this == AlarmKind.Repeat

package de.oscar.tagesplan.alarm

import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.os.Build
import de.oscar.tagesplan.MainActivity
import de.oscar.tagesplan.data.FeatureStore
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.data.Quest
import de.oscar.tagesplan.data.QuestStore
import de.oscar.tagesplan.data.RatingStore
import de.oscar.tagesplan.logic.REPEAT_LIMIT_MINUTES
import de.oscar.tagesplan.logic.SNOOZE_MINUTES
import de.oscar.tagesplan.logic.breakfastDone
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.nextBlockAlarm
import de.oscar.tagesplan.logic.nextWakeTime
import de.oscar.tagesplan.logic.scoreMorning
import java.time.LocalDateTime
import java.time.ZoneId

/** Setzt den einen Systemwecker der App: Weckzeit, Wiederholung oder Probe, je nachdem was zuerst kommt. */
object Alarm {
    private fun fireIntent(context: Context) =
        PendingIntent.getBroadcast(context, 0, Intent(context, AlarmReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun canExact(context: Context) =
        Build.VERSION.SDK_INT < 31 || context.getSystemService(AlarmManager::class.java).canScheduleExactAlarms()

    /** Nach jeder Änderung aufrufen (Plan, Frühstück, Schalter, Neustart, nach dem Klingeln). */
    fun sync(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val store = AlarmStore(context)
        am.cancel(fireIntent(context))
        val (at, kind) = next(context) ?: run {
            store.pendingAt = null
            store.pendingKind = null
            return
        }
        store.pendingAt = at
        store.pendingKind = kind
        val millis = at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        val show = PendingIntent.getActivity(context, 0, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        if (canExact(context)) {
            // Echter Wecker: weckt auch aus dem Tiefschlaf, Android zeigt ihn als nächsten Wecker an.
            am.setAlarmClock(AlarmManager.AlarmClockInfo(millis, show), fireIntent(context))
        } else {
            // shortcut: ohne Erlaubnis „Wecker und Erinnerungen“ nur ungefähr; Optionen zeigen das als FEHLT.
            am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, millis, fireIntent(context))
        }
    }

    /** Nächster Wecker mit Art; null = keiner. */
    fun next(context: Context): Pair<LocalDateTime, AlarmKind>? {
        val store = AlarmStore(context)
        val now = LocalDateTime.now()
        if (!store.featureOn) return null
        val candidates = mutableListOf<Pair<LocalDateTime, AlarmKind>>()
        store.testAt?.takeIf { it.isAfter(now) }?.let { candidates += it to AlarmKind.Test }
        if (store.wakeActive) {
            val repeat = store.repeatAt
            val morning = store.morning
            if (repeat != null && repeat.isAfter(now) && morning != null && repeats(context) && !breakfastDone(QuestStore(context).load(), morning.toLocalDate())) {
                candidates += repeat to AlarmKind.Repeat
            }
            // Weckzeit je Tag aus dessen Vorlage (Wochentag, Datum, Abend-Wahl); ohne „Aufstehen“ an dem Tag kein Wecker.
            // Frühstück schon abgehakt: der Morgenwecker dieses Tages ist aus, erst der nächste zählt.
            val templates = PlanStore(context).templates()
            nextWakeTime(templates, now)?.let { at ->
                val next = if (breakfastDone(QuestStore(context).load(), at.toLocalDate())) nextWakeTime(templates, at) else at
                next?.let { candidates += it to AlarmKind.Wake }
            }
        }
        if (store.napActive) PlanStore(context).let { p -> nextBlockAlarm(p.week(), now, p.load(), p::eveningChoice) }?.let { candidates += it to AlarmKind.BlockEnd }
        return candidates.minByOrNull { it.first }
    }

    /** Wiederholen bis zum Frühstück nur mit Küche: ohne Teller und Schieber ließe es sich nicht abhaken. */
    fun repeats(context: Context) = FeatureStore(context).load().breakfastRepeats

    /** Nach dem Klingeln: in [SNOOZE_MINUTES] wieder, solange Frühstück offen ist und die Sicherheitsgrenze nicht erreicht. */
    fun planRepeat(context: Context) {
        val store = AlarmStore(context)
        val morning = store.morning
        val now = LocalDateTime.now()
        val open = morning != null && !breakfastDone(QuestStore(context).load(), morning.toLocalDate())
        store.repeatAt = if (store.wakeActive && open && repeats(context) && now.isBefore(morning!!.plusMinutes(REPEAT_LIMIT_MINUTES))) now.plusMinutes(SNOOZE_MINUTES) else null
        sync(context)
    }

    /**
     * Erstes „Aufstehen“ des Morgens: Zeitpunkt speichern, Aufsteh- und Schlaf-Punkte gutschreiben, Zusammenfassung zurück.
     * Danach am selben Tag nur noch die gespeicherte Zusammenfassung.
     */
    fun wakeUp(context: Context): String? {
        val store = AlarmStore(context)
        val morning = store.morning ?: return null
        val now = LocalDateTime.now()
        val today = now.toLocalDate()
        if (store.scoredOn == today) return store.summary
        val plans = PlanStore(context)
        val score = scoreMorning(plans.templates(), plans.days(), ScreenLog.sessions(context), morning, now)
        val quests = QuestStore(context)
        quests.save(
            quests.load()
                .toggle(Quest("wake", "Aufstehen", score.wakePoints), today)
                .toggle(Quest("sleep", "Schlafzeit", score.sleepPoints), today),
        )
        val late = if (score.minutesLate == 0L) "pünktlich" else "${score.minutesLate} Min nach dem Wecker"
        val summary = "Aufgestanden ${formatClock(now.toLocalTime())}, $late: +${score.wakePoints} P\n" +
            (score.screenMinutes?.let { "Schlafzeit: $it Min Bildschirm: +${score.sleepPoints} P" } ?: "Schlafzeit: kein Block „Schlafen“ in dieser Nacht")
        store.scoredOn = today
        store.summary = summary
        RatingStore(context).recordMorning(today, score.minutesLate, score.screenMinutes)
        return summary
    }
}

/** Vom System zur Weckzeit gerufen: startet das Klingeln. */
class AlarmReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        AlarmService.fire(context)
    }
}

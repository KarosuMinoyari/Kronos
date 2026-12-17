/*
 * Frage „Wo isst du heute?“ als Benachrichtigung.
 */
package de.oscar.tagesplan.alarm

import android.app.AlarmManager
import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import de.oscar.tagesplan.MainActivity
import de.oscar.tagesplan.R
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanEditing.timeOf
import de.oscar.tagesplan.global.logik.WeekRules.nextEveningAsk
import de.oscar.tagesplan.global.logik.WeekRules.variantLabel
import de.oscar.tagesplan.lock.LockCardService
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Abend-Wahl des Wochenplans: Wahl speichern und Frage „Wo isst du heute?“ vor „ab“ (ungefähr pünktlich reicht). */
object EveningReminder {
    /** Benachrichtigungskanal der Frage zur Abend-Wahl */
    private const val CHANNEL_ID = "evening"
    /** Feste Nummer: eine neue Frage ersetzt die alte */
    private const val NOTIFICATION_ID = 4
    /** Alarm: jetzt fragen */
    private const val ACTION_ASK = "de.oscar.tagesplan.EVENING_ASK"
    /** Knopf in der Benachrichtigung: Variante gewählt */
    private const val ACTION_PICK = "de.oscar.tagesplan.EVENING_PICK"

    /**
     * Baut den PendingIntent für die Abend-Frage.
     *
     * @param context Android-Context
     * @return PendingIntent an [EveningReceiver]
     */
    private fun askIntent(context: Context) = PendingIntent.getBroadcast(
        context, 4, Intent(context, EveningReceiver::class.java).setAction(ACTION_ASK), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
    )

    /**
     * Wahl für [date] speichern; Plan, Karte, Benachrichtigung, Block-Wecker und Frage folgen sofort. Rating nimmt die Wahl beim Bewerten des Tages.
     *
     * @param context Android-Context
     * @param date Datum
     * @param name Name
     */
    fun choose(context: Context, date: LocalDate, name: String) {
        PlanStore(context).chooseEvening(date, name)
        context.getSystemService(NotificationManager::class.java).cancel(NOTIFICATION_ID)
        LockCardService.refresh(context)
        Alarm.sync(context)
        sync(context)
    }

    /**
     * Nach Import, Schalter, Wahl, App-Start und Neustart.
     *
     * @param context Android-Context
     */
    fun sync(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(askIntent(context))
        val plans = PlanStore(context)
        if (!plans.eveningAsk) return
        val (at, _) = nextEveningAsk(plans.week(), LocalDateTime.now()) { plans.eveningChoice(it) != null } ?: return
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), askIntent(context))
    }

    /**
     * Zeigt die Frage mit einem Knopf je Variante.
     *
     * @param context Android-Context
     */
    fun show(context: Context) {
        val plans = PlanStore(context)
        val today = LocalDate.now()
        val evening = plans.week()?.dayOn(today)?.evening ?: return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!plans.eveningAsk || plans.eveningChoice(today) != null || !nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Abend-Wahl", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val builder = Notification.Builder(context, CHANNEL_ID)
            .setSmallIcon(R.drawable.ic_stat_kronos)
            .setContentTitle("Wo isst du heute?")
            .setContentText("Ab ${formatClock(timeOf(evening.fromMin))}. Ohne Wahl: ${variantLabel(evening.default)}.")
            .setAutoCancel(true)
            .setContentIntent(open)
        // Android zeigt höchstens drei Knöpfe; weitere Varianten gibt es in der App.
        evening.variants.keys.take(3).forEachIndexed { i, name ->
            val pick = Intent(context, EveningReceiver::class.java).setAction(ACTION_PICK).putExtra("date", today.toString()).putExtra("name", name)
            val pi = PendingIntent.getBroadcast(context, 40 + i, pick, PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)
            builder.addAction(Notification.Action.Builder(null, variantLabel(name), pi).build())
        }
        nm.notify(NOTIFICATION_ID, builder.build())
    }

    /**
     * Verarbeitet die Frage-Zeit oder den gewählten Knopf.
     *
     * @param context Android-Context
     * @param intent auslösender Intent
     */
    internal fun handle(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_ASK -> { show(context); sync(context) }
            ACTION_PICK -> {
                val date = intent.getStringExtra("date")?.let { runCatching { LocalDate.parse(it) }.getOrNull() } ?: return
                choose(context, date, intent.getStringExtra("name") ?: return)
            }
        }
    }
}

/** Empfängt Frage-Alarm und Knopfdruck. */
class EveningReceiver : BroadcastReceiver() {
    /**
     * Reicht den Intent weiter.
     *
     * @param context Android-Context
     * @param intent auslösender Intent
     */
    override fun onReceive(context: Context, intent: Intent) = EveningReminder.handle(context, intent)
}

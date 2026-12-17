/*
 * Benachrichtigung zum Wochen-Rückblick.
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
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.OverviewStats.nextRecap
import de.oscar.tagesplan.kueche.logik.OverviewStats.weekRecap
import de.oscar.tagesplan.kueche.logik.OverviewStats.weekStart
import java.time.LocalDate
import java.time.LocalDateTime
import java.time.ZoneId

/** Benachrichtigung zum Wochen-Recap (sonntags, ungefähr pünktlich; nur wenn in der Woche Mahlzeiten eingetragen sind). */
object RecapReminder {
    /** Benachrichtigungskanal des Wochen-Recaps */
    private const val CHANNEL_ID = "recap"
    /** Extra für MainActivity: Küche mit geöffnetem Recap. */
    const val OPEN_RECAP = "recap"

    /**
     * Baut den PendingIntent des Rückblicks.
     *
     * @param context Android-Context
     * @return PendingIntent an [RecapReceiver]
     */
    private fun intent(context: Context) =
        PendingIntent.getBroadcast(context, 6, Intent(context, RecapReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /**
     * Plant die nächste Benachrichtigung zum Wochen-Rückblick.
     *
     * @param context Android-Context
     */
    fun sync(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(intent(context))
        if (!KitchenStore(context).kitchenOn) return // Küche aus: kein Recap, beim Einschalten neu geplant
        val at = nextRecap(LocalDateTime.now(), KitchenStore(context).recapAt)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent(context))
    }

    /**
     * Zeigt die Benachrichtigung zum Rückblick.
     *
     * @param context Android-Context
     */
    fun show(context: Context) {
        val nm = context.getSystemService(NotificationManager::class.java)
        val records = MealStore(context).records
        val monday = weekStart(LocalDate.now())
        if (!KitchenStore(context).kitchenOn || records.none { !it.day.isBefore(monday) } || !nm.areNotificationsEnabled()) return
        val meals = MealStore(context)
        val recap = weekRecap(records, monday, KitchenStore(context).averageDays, meals.snacks)
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Wochen-Recap", NotificationManager.IMPORTANCE_DEFAULT))
        val open = PendingIntent.getActivity(
            context, 6,
            Intent(context, MainActivity::class.java).putExtra(OPEN_RECAP, true).addFlags(Intent.FLAG_ACTIVITY_CLEAR_TOP or Intent.FLAG_ACTIVITY_SINGLE_TOP),
            PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        nm.notify(
            6,
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_kronos)
                .setContentTitle("Dein Wochen-Recap")
                .setContentText("Essen: ${formatEuro(recap.away + recap.cooked + recap.snacks)} diese Woche")
                .setAutoCancel(true)
                .setContentIntent(open)
                .build(),
        )
    }
}

/** Empfängt den Rückblick-Termin. */
class RecapReceiver : BroadcastReceiver() {
    /**
     * Zeigt die Benachrichtigung und plant die nächste.
     *
     * @param context Android-Context
     * @param intent auslösender Intent
     */
    override fun onReceive(context: Context, intent: Intent) {
        RecapReminder.show(context)
        RecapReminder.sync(context)
    }
}

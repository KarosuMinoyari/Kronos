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
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.logic.formatIngredient
import java.time.LocalDateTime
import java.time.ZoneId

/** Ruhige tägliche Erinnerung an die Einkaufsliste (nur wenn etwas draufsteht). Ungefähr pünktlich reicht. */
object KitchenReminder {
    private const val CHANNEL_ID = "kitchen"
    private const val NOTIFICATION_ID = 3

    private fun intent(context: Context) =
        PendingIntent.getBroadcast(context, 3, Intent(context, KitchenReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /** Nach Änderung von Schalter/Uhrzeit, nach Neustart und nach jeder Erinnerung. */
    fun sync(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(intent(context))
        val store = KitchenStore(context)
        if (!store.reminderOn) return
        val now = LocalDateTime.now()
        val today = now.toLocalDate().atTime(store.reminderAt)
        val at = if (today.isAfter(now)) today else today.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent(context))
    }

    fun show(context: Context) {
        val list = KitchenStore(context).shopping()
        val nm = context.getSystemService(NotificationManager::class.java)
        if (list.isEmpty() || !nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Einkaufsliste", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, 3, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val text = list.joinToString(", ", transform = ::formatIngredient)
        nm.notify(
            NOTIFICATION_ID,
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_kronos)
                .setContentTitle("Einkaufen: ${list.size} ${if (list.size == 1) "Sache" else "Sachen"}")
                .setContentText(text)
                .setStyle(Notification.BigTextStyle().bigText(text))
                .setAutoCancel(true)
                .setContentIntent(open)
                .build(),
        )
    }
}

class KitchenReminderReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        KitchenReminder.show(context)
        KitchenReminder.sync(context)
    }
}

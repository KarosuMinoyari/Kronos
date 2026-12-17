/*
 * Erinnerung mit der Einkaufsliste und Hinweis bei knappem Vorrat.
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
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.Ingredients.formatIngredient
import java.time.LocalDateTime
import java.time.ZoneId

/** Ruhige tägliche Erinnerung an die Einkaufsliste (nur wenn etwas draufsteht). Ungefähr pünktlich reicht. */
object KitchenReminder {
    /** Benachrichtigungskanal der Küche */
    private const val CHANNEL_ID = "kitchen"
    /** Feste Nummer der täglichen Einkaufs-Erinnerung */
    private const val NOTIFICATION_ID = 3
    /** Feste Nummer des Hinweises auf knappe Standardsachen */
    private const val LOW_ID = 4

    /**
     * Baut den PendingIntent der Erinnerung.
     *
     * @param context Android-Context
     * @return PendingIntent an [KitchenReminderReceiver]
     */
    private fun intent(context: Context) =
        PendingIntent.getBroadcast(context, 3, Intent(context, KitchenReminderReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    /**
     * Nach Änderung von Schalter/Uhrzeit, nach Neustart und nach jeder Erinnerung.
     *
     * @param context Android-Context
     */
    fun sync(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        am.cancel(intent(context))
        val store = KitchenStore(context)
        if (!store.reminderOn || !store.kitchenOn) return
        val now = LocalDateTime.now()
        val today = now.toLocalDate().atTime(store.reminderAt)
        val at = if (today.isAfter(now)) today else today.plusDays(1)
        am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at.atZone(ZoneId.systemDefault()).toInstant().toEpochMilli(), intent(context))
    }

    /**
     * Standardsachen sind gerade unter ihre Mindestmenge gefallen (nach Kochen oder Stand von Hand): sofort eine ruhige
     * Benachrichtigung, sie stehen schon auf der Einkaufsliste. Abschaltbar in Optionen → Küche.
     *
     * @param context Android-Context
     * @param items Zutaten
     */
    fun notifyLow(context: Context, items: List<Ingredient>) {
        val nm = context.getSystemService(NotificationManager::class.java)
        if (items.isEmpty() || !KitchenStore(context).let { it.lowAlertOn && it.kitchenOn } || !nm.areNotificationsEnabled()) return
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Einkaufsliste", NotificationManager.IMPORTANCE_LOW))
        val open = PendingIntent.getActivity(context, 4, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE)
        val names = items.joinToString(", ") { it.name }
        nm.notify(
            LOW_ID,
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_kronos)
                .setContentTitle("Einkaufen: $names wird knapp")
                .setContentText("Steht auf der Einkaufsliste.")
                .setAutoCancel(true)
                .setContentIntent(open)
                .build(),
        )
    }

    /**
     * Zeigt die Einkaufsliste als Benachrichtigung, wenn etwas draufsteht.
     *
     * @param context Android-Context
     */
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

/** Empfängt die tägliche Erinnerung. */
class KitchenReminderReceiver : BroadcastReceiver() {
    /**
     * Zeigt die Liste und plant den nächsten Tag.
     *
     * @param context Android-Context
     * @param intent auslösender Intent
     */
    override fun onReceive(context: Context, intent: Intent) {
        KitchenReminder.show(context)
        KitchenReminder.sync(context)
    }
}

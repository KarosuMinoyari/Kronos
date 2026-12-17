/*
 * Benachrichtigung bei fast ausgeschöpftem Monatsbudget.
 */
package de.oscar.tagesplan.alarm

import android.app.Notification
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import de.oscar.tagesplan.MainActivity
import de.oscar.tagesplan.R
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.daten.MealStore
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.SnackBudget.budgetReached
import de.oscar.tagesplan.kueche.logik.SnackBudget.monthSpent
import java.time.LocalDate
import java.time.YearMonth

/** Einmal im Monat eine ruhige Warnung, sobald 80 % des Monatsbudgets fürs Essen erreicht sind (abschaltbar). */
object BudgetAlert {
    /** Benachrichtigungskanal der Budget-Warnung (nie ändern, sonst gehen Nutzereinstellungen verloren) */
    private const val CHANNEL_ID = "budget"

    /**
     * Prüft das Monatsbudget und warnt höchstens einmal je Monat.
     *
     * @param context Android-Context
     */
    fun check(context: Context) {
        val kitchen = KitchenStore(context)
        val today = LocalDate.now()
        val month = YearMonth.from(today).toString()
        val meals = MealStore(context)
        val spent = monthSpent(meals.records, meals.snacks, today)
        if (!kitchen.kitchenOn || !kitchen.budgetAlertOn || kitchen.budgetAlerted == month || !budgetReached(spent, kitchen.budgetCents)) return
        val nm = context.getSystemService(NotificationManager::class.java)
        if (!nm.areNotificationsEnabled()) return
        kitchen.budgetAlerted = month
        nm.createNotificationChannel(NotificationChannel(CHANNEL_ID, "Monatsbudget", NotificationManager.IMPORTANCE_DEFAULT))
        nm.notify(
            7,
            Notification.Builder(context, CHANNEL_ID)
                .setSmallIcon(R.drawable.ic_stat_kronos)
                .setContentTitle("Essensbudget: 80 % erreicht")
                .setContentText("${formatEuro(spent)} von ${formatEuro(kitchen.budgetCents)} diesen Monat ausgegeben.")
                .setAutoCancel(true)
                .setContentIntent(PendingIntent.getActivity(context, 7, Intent(context, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE))
                .build(),
        )
    }
}

/*
 * Apps, die trotz Sperre offen bleiben.
 */
package de.oscar.tagesplan.nachtmodus.daten

import android.content.Context
import android.content.Intent
import android.provider.AlarmClock
import android.telecom.TelecomManager
import android.view.inputmethod.InputMethodManager

/**
 * Telefon, Wecker und Notruf: immer offen, in den Optionen aufgelistet.
 *
 * @param context Android-Context
 * @return Paketnamen
 */
fun exceptionApps(context: Context): Set<String> {
    val pm = context.packageManager
    val known = listOf(
        // Telefon
        "com.android.phone", "com.android.server.telecom", "com.android.incallui", "com.android.dialer", "com.google.android.dialer",
        // Wecker
        "com.android.deskclock", "com.google.android.deskclock", "com.sec.android.app.clockpackage",
        // Notruf
        "com.android.emergency", "com.google.android.apps.safetyhub",
    )
    return (known + listOfNotNull(
        context.getSystemService(TelecomManager::class.java)?.defaultDialerPackage,
        Intent(AlarmClock.ACTION_SHOW_ALARMS).resolveActivity(pm)?.packageName,
    )).toSet()
}

/**
 * Ausnahmen plus das, ohne das das Handy nicht bedienbar wäre: Kronos, Startbildschirm, Tastatur, Systemoberfläche.
 *
 * @param context Android-Context
 * @return Paketnamen
 */
internal fun allowedApps(context: Context): Set<String> {
    val homes = context.packageManager.queryIntentActivities(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME), 0)
        .map { it.activityInfo.packageName }
        // Die Einstellungen melden sich selbst als Not-Startbildschirm: sie bleiben gesperrt.
        .filter { it != "com.android.settings" }
    val keyboards = context.getSystemService(InputMethodManager::class.java).enabledInputMethodList.map { it.packageName }
    return exceptionApps(context) + homes + keyboards + listOf(
        context.packageName, "com.android.systemui",
        "com.android.permissioncontroller", "com.google.android.permissioncontroller",
    )
}

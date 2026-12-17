/*
 * Bedienungshilfe der App-Sperre. Der Paketname bleibt, sonst verliert Android die erteilte Freigabe.
 */
package de.oscar.tagesplan.night

import android.accessibilityservice.AccessibilityService
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.provider.Settings
import android.view.accessibility.AccessibilityEvent
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.nachtmodus.daten.NightStore
import de.oscar.tagesplan.nachtmodus.daten.allowedApps
import de.oscar.tagesplan.nachtmodus.logik.NightMode.inNight
import de.oscar.tagesplan.nachtmodus.logik.nightEnd
import de.oscar.tagesplan.nachtmodus.ui.BlockActivity
import java.time.LocalTime

/**
 * Bedienungshilfe: merkt sich nur, welche App vorn ist (keine Inhalte, nichts wird gespeichert), und legt nachts
 * den [BlockActivity]-Hinweis über alles, was keine Ausnahme ist.
 * shortcut: geteilter Bildschirm und Bild-in-Bild werden nicht erkannt; bei Bedarf über die Fensterliste prüfen.
 */
class AppLockService : AccessibilityService() {
    private var front: String? = null

    // Kommt nur bei wachem Gerät: greift, wenn die Sperrzeit beginnt, während eine App schon offen ist.
    private val tick = object : BroadcastReceiver() {
        /**
         * Prüft bei jedem Takt, ob jetzt gesperrt werden muss.
         *
         * @param context Android-Context
         * @param intent auslösender Intent
         */
        override fun onReceive(context: Context, intent: Intent) = check()
    }

    /** Meldet den Minutentakt an. */
    override fun onServiceConnected() {
        val filter = IntentFilter(Intent.ACTION_TIME_TICK).apply { addAction(Intent.ACTION_USER_PRESENT) }
        ContextCompat.registerReceiver(this, tick, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /**
     * Merkt die vordere App und prüft die Sperre.
     *
     * @param event Ereignis vom System
     */
    override fun onAccessibilityEvent(event: AccessibilityEvent) {
        val pkg = event.packageName?.toString() ?: return
        val cls = event.className?.toString() ?: return
        // Nur echte Activities: Dialoge, Toasts und Tastatur ändern die App im Vordergrund nicht.
        try {
            packageManager.getActivityInfo(ComponentName(pkg, cls), 0)
        } catch (e: PackageManager.NameNotFoundException) {
            return
        }
        front = pkg
        check()
    }

    /** Öffnet die Sperr-Ansicht, wenn die App nachts nicht erlaubt ist. */
    private fun check() {
        val app = front ?: return
        val store = NightStore(this)
        if (!store.lockActive || !inNight(LocalTime.now(), store.lockFrom, nightEnd(this)) || app in allowedApps(this)) return
        startActivity(Intent(this, BlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    /** Wird vom System verlangt, hier ohne Aufgabe. */
    override fun onInterrupt() {}

    /**
     * Meldet den Takt ab.
     *
     * @param intent auslösender Intent
     * @return false, kein erneutes Binden
     */
    override fun onUnbind(intent: Intent?): Boolean {
        runCatching { unregisterReceiver(tick) }
        return false
    }

    /** Abfragen von außen. */
    companion object {
        /**
         * Ob die Bedienungshilfe eingeschaltet ist.
         *
         * @param context Android-Context
         * @return true, wenn aktiv
         */
        fun isEnabled(context: Context): Boolean {
            val own = ComponentName(context, AppLockService::class.java)
            return Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == own }
        }
    }
}

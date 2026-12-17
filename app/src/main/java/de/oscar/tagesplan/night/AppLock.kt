package de.oscar.tagesplan.night

import android.accessibilityservice.AccessibilityService
import android.app.Activity
import android.content.BroadcastReceiver
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.content.pm.PackageManager
import android.graphics.Color
import android.os.Bundle
import android.provider.AlarmClock
import android.provider.Settings
import android.telecom.TelecomManager
import android.view.Gravity
import android.view.accessibility.AccessibilityEvent
import android.view.inputmethod.InputMethodManager
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.inNight
import java.time.LocalTime

/** Telefon, Wecker und Notruf: immer offen, in den Optionen aufgelistet. */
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

/** Ausnahmen plus das, ohne das das Handy nicht bedienbar wäre: Kronos, Startbildschirm, Tastatur, Systemoberfläche. */
private fun allowedApps(context: Context): Set<String> {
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

/**
 * Bedienungshilfe: merkt sich nur, welche App vorn ist (keine Inhalte, nichts wird gespeichert), und legt nachts
 * den [BlockActivity]-Hinweis über alles, was keine Ausnahme ist.
 * shortcut: geteilter Bildschirm und Bild-in-Bild werden nicht erkannt; bei Bedarf über die Fensterliste prüfen.
 */
class AppLockService : AccessibilityService() {
    private var front: String? = null

    // Kommt nur bei wachem Gerät: greift, wenn die Sperrzeit beginnt, während eine App schon offen ist.
    private val tick = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = check()
    }

    override fun onServiceConnected() {
        val filter = IntentFilter(Intent.ACTION_TIME_TICK).apply { addAction(Intent.ACTION_USER_PRESENT) }
        ContextCompat.registerReceiver(this, tick, filter, ContextCompat.RECEIVER_NOT_EXPORTED)
    }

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

    private fun check() {
        val app = front ?: return
        val store = NightStore(this)
        if (!store.lockOn || !inNight(LocalTime.now(), store.lockFrom, nightEnd(this)) || app in allowedApps(this)) return
        startActivity(Intent(this, BlockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
    }

    override fun onInterrupt() {}

    override fun onUnbind(intent: Intent?): Boolean {
        runCatching { unregisterReceiver(tick) }
        return false
    }

    companion object {
        fun isEnabled(context: Context): Boolean {
            val own = ComponentName(context, AppLockService::class.java)
            return Settings.Secure.getString(context.contentResolver, Settings.Secure.ENABLED_ACCESSIBILITY_SERVICES)
                .orEmpty().split(':').any { ComponentName.unflattenFromString(it) == own }
        }
    }
}

/** Vollbild statt der gesperrten App. Eine Activity, damit Anrufe und Notruf darüber erscheinen. */
class BlockActivity : Activity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (32 * resources.displayMetrics.density).toInt()
        fun text(value: String, size: Float, color: Int) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, pad / 2)
        }
        fun button(label: String, onClick: () -> Unit) = Button(this).apply { text = label; setOnClickListener { onClick() } }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(pad, pad, pad, pad)
            addView(text("Mach morgen weiter", 30f, Color.WHITE))
            addView(text("Apps sind bis ${formatClock(nightEnd(context))} gesperrt.\nTelefon, Wecker und Notruf bleiben offen.", 16f, Color.GRAY))
            addView(button("Startbildschirm") { home() })
            addView(button("Telefon") { runCatching { startActivity(Intent(Intent.ACTION_DIAL)) } })
        })
    }

    @Deprecated("Zurück führt nie in die gesperrte App")
    override fun onBackPressed() = home()

    private fun home() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    override fun onStop() {
        super.onStop()
        finish()
    }
}

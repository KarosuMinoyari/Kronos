package de.oscar.tagesplan.night

import android.app.Activity
import android.app.AlarmManager
import android.app.PendingIntent
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
import android.provider.Settings
import android.util.TypedValue
import android.view.Gravity
import android.view.MotionEvent
import android.view.ViewConfiguration
import android.view.WindowManager
import android.widget.FrameLayout
import android.widget.TextView
import androidx.compose.ui.graphics.toArgb
import androidx.core.content.ContextCompat
import androidx.core.content.res.ResourcesCompat
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import de.oscar.tagesplan.R
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.ScreenLog
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.data.ShopStore
import de.oscar.tagesplan.logic.DEFAULT_CLOCK_FROM
import de.oscar.tagesplan.logic.DEFAULT_LOCK_FROM
import de.oscar.tagesplan.logic.NIGHT_END_FALLBACK
import de.oscar.tagesplan.logic.burnInStep
import de.oscar.tagesplan.logic.inNight
import de.oscar.tagesplan.logic.nextStart
import de.oscar.tagesplan.logic.wakeBlock
import de.oscar.tagesplan.ui.cardPaint
import java.time.LocalDateTime
import java.time.LocalTime
import java.time.ZoneId
import kotlin.math.hypot
import kotlin.math.min

/** Nachtmodus: zwei getrennte Schalter und ihre Startzeiten (SharedPreferences „night“). Standard aus. */
class NightStore(context: Context) {
    private val prefs = context.getSharedPreferences("night", Context.MODE_PRIVATE)

    var clockOn: Boolean
        get() = prefs.getBoolean("clockOn", false)
        set(v) = prefs.edit().putBoolean("clockOn", v).apply()
    var lockOn: Boolean
        get() = prefs.getBoolean("lockOn", false)
        set(v) = prefs.edit().putBoolean("lockOn", v).apply()
    var clockFrom: LocalTime
        get() = prefs.getString("clockFrom", null)?.let(LocalTime::parse) ?: DEFAULT_CLOCK_FROM
        set(v) = prefs.edit().putString("clockFrom", v.toString()).apply()
    var lockFrom: LocalTime
        get() = prefs.getString("lockFrom", null)?.let(LocalTime::parse) ?: DEFAULT_LOCK_FROM
        set(v) = prefs.edit().putString("lockFrom", v.toString()).apply()
}

/** Die Nacht endet zur Aufstehzeit des Tagesplans (wie der Wecker). */
fun nightEnd(context: Context): LocalTime = wakeBlock(PlanStore(context).load())?.start ?: NIGHT_END_FALLBACK

/** Startet die Nachtuhr zur eingestellten Zeit (eigener Alarm, unabhängig vom Wecker). */
object NightClock {
    private fun intent(context: Context) =
        PendingIntent.getBroadcast(context, 0, Intent(context, NightClockReceiver::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT)

    fun sync(context: Context) {
        val am = context.getSystemService(AlarmManager::class.java)
        val store = NightStore(context)
        am.cancel(intent(context))
        if (!store.clockOn) return
        val at = nextStart(LocalDateTime.now(), store.clockFrom).atZone(ZoneId.systemDefault()).toInstant().toEpochMilli()
        if (Alarm.canExact(context)) am.setExactAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
        else am.setAndAllowWhileIdle(AlarmManager.RTC_WAKEUP, at, intent(context))
    }
}

class NightClockReceiver : BroadcastReceiver() {
    override fun onReceive(context: Context, intent: Intent) {
        // Ohne „Über anderen Apps anzeigen“ blockiert Android den Start aus dem Hintergrund.
        if (NightStore(context).clockOn && Settings.canDrawOverlays(context)) {
            context.startActivity(Intent(context, NightClockActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        }
        NightClock.sync(context)
    }
}

/**
 * Sehr große Uhr auf Schwarz, stark gedimmt, Bildschirm bleibt an. Neu gezeichnet wird nur beim Minutenwechsel.
 * Wischen, Zurück oder Verlassen schließt sie; Ausschalten des Bildschirms nicht.
 */
class NightClockActivity : Activity() {
    private lateinit var time: TextView
    private var downX = 0f
    private var downY = 0f

    private val tick = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) = update()
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        open = true
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
            setTurnScreenOn(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED or WindowManager.LayoutParams.FLAG_TURN_SCREEN_ON)
        }
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON)
        window.attributes = window.attributes.apply {
            screenBrightness = 0.01f
            if (Build.VERSION.SDK_INT >= 28) layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        val metrics = resources.displayMetrics
        time = TextView(this).apply {
            gravity = Gravity.CENTER
            includeFontPadding = false
            typeface = ResourcesCompat.getFont(context, R.font.jetbrains_mono)
            // Zwei Ziffern je Zeile (ca. 1,2 em) füllen die Breite; quer begrenzt die Höhe.
            setTextSize(TypedValue.COMPLEX_UNIT_PX, min(metrics.widthPixels * 0.6f, metrics.heightPixels * 0.34f))
            setLineSpacing(0f, 0.95f)
            setTextColor(cardPaint(ShopStore(context).load().colorItem.id).accent.toArgb())
        }
        setContentView(FrameLayout(this).apply {
            setBackgroundColor(Color.BLACK)
            contentDescription = "Nachtuhr. Wischen schließt."
            addView(time, FrameLayout.LayoutParams(FrameLayout.LayoutParams.MATCH_PARENT, FrameLayout.LayoutParams.MATCH_PARENT))
        })
        WindowCompat.setDecorFitsSystemWindows(window, false)
        WindowInsetsControllerCompat(window, window.decorView).apply {
            systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
            hide(WindowInsetsCompat.Type.systemBars()) // Statusleiste würde einbrennen
        }
        ContextCompat.registerReceiver(this, tick, IntentFilter(Intent.ACTION_TIME_TICK), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    private fun update() {
        val now = LocalTime.now()
        if (!inNight(now, NightStore(this).clockFrom, nightEnd(this))) return finish()
        time.text = "%02d\n%02d".format(now.hour, now.minute)
        val (x, y) = burnInStep(System.currentTimeMillis() / 60_000)
        val step = 6 * resources.displayMetrics.density
        time.translationX = x * step
        time.translationY = y * step
    }

    override fun onResume() {
        super.onResume()
        // Die Uhr ist kein Handy-Gebrauch: für die Schlaf-Wertung gilt der Bildschirm als aus.
        visible = true
        ScreenLog.off(this)
        update()
    }

    override fun onPause() {
        visible = false
        if (getSystemService(PowerManager::class.java).isInteractive) ScreenLog.on(this)
        super.onPause()
    }

    override fun onStop() {
        // Bei eingeschaltetem Bildschirm verlassen (Home, andere App): Uhr ist weg. Power-Taste: bleibt.
        if (getSystemService(PowerManager::class.java).isInteractive && !isChangingConfigurations) finish()
        super.onStop()
    }

    override fun onDestroy() {
        unregisterReceiver(tick)
        open = false
        super.onDestroy()
    }

    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) { downX = event.x; downY = event.y }
        if (event.action == MotionEvent.ACTION_UP && hypot(event.x - downX, event.y - downY) > ViewConfiguration.get(this).scaledTouchSlop * 4) finish()
        return true
    }

    companion object {
        /** Offen (auch bei ausgeschaltetem Bildschirm): dann legt sich die Sperrbildschirm-Karte nicht darüber. */
        var open = false
            private set
        /** Gerade im Vordergrund: Bildschirmzeit zählt nicht. */
        var visible = false
            private set
    }
}

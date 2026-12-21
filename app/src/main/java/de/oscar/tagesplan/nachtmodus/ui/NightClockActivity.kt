/*
 * Die große Nachtuhr.
 */
package de.oscar.tagesplan.nachtmodus.ui

import android.app.Activity
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.graphics.Color
import android.os.Build
import android.os.Bundle
import android.os.PowerManager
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
import de.oscar.tagesplan.alarm.ScreenLog
import de.oscar.tagesplan.global.daten.ShopStore
import de.oscar.tagesplan.global.ui.cardPaint
import de.oscar.tagesplan.nachtmodus.daten.NightStore
import de.oscar.tagesplan.nachtmodus.logik.NightMode.burnInStep
import de.oscar.tagesplan.nachtmodus.logik.NightMode.inNight
import de.oscar.tagesplan.nachtmodus.logik.nightEnd
import java.time.LocalTime
import kotlin.math.hypot
import kotlin.math.min

/**
 * Sehr große Uhr auf Schwarz, stark gedimmt, Bildschirm bleibt an. Neu gezeichnet wird nur beim Minutenwechsel.
 * Wischen, Zurück oder Verlassen schließt sie; Ausschalten des Bildschirms nicht.
 */
class NightClockActivity : Activity() {
    private lateinit var time: TextView
    private var downX = 0f
    private var downY = 0f

    private val tick = object : BroadcastReceiver() {
        /**
         * Aktualisiert die Uhr jede Minute.
         *
         * @param context Android-Context
         * @param intent auslösender Intent
         */
        override fun onReceive(context: Context, intent: Intent) = update()
    }

    /**
     * Richtet die dunkle Vollbild-Uhr ein.
     *
     * @param savedInstanceState gesicherter Zustand der Activity
     */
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
            screenBrightness = NightStore(this@NightClockActivity).clockBrightness / 100f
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

    /** Zeichnet die Uhrzeit oder beendet sich am Ende der Nacht. */
    private fun update() {
        val now = LocalTime.now()
        if (!inNight(now, NightStore(this).clockFrom, nightEnd(this))) return finish()
        time.text = "%02d\n%02d".format(now.hour, now.minute)
        val (x, y) = burnInStep(System.currentTimeMillis() / 60_000)
        val step = 6 * resources.displayMetrics.density
        time.translationX = x * step
        time.translationY = y * step
    }

    /** Pausiert die Erfassung der Bildschirmzeit. */
    override fun onResume() {
        super.onResume()
        // Die Uhr ist kein Handy-Gebrauch: für die Schlaf-Wertung gilt der Bildschirm als aus.
        visible = true
        window.addFlags(WindowManager.LayoutParams.FLAG_KEEP_SCREEN_ON) // Bildschirm bleibt an, solange die Uhr offen ist
        ScreenLog.off(this)
        update()
    }

    /** Setzt die Erfassung fort. */
    override fun onPause() {
        visible = false
        if (getSystemService(PowerManager::class.java).isInteractive) ScreenLog.on(this)
        super.onPause()
    }

    /** Beendet die Uhr, wenn sie bei eingeschaltetem Bildschirm verlassen wird. */
    override fun onStop() {
        // Bei eingeschaltetem Bildschirm verlassen (Home, andere App): Uhr ist weg. Power-Taste: bleibt.
        if (getSystemService(PowerManager::class.java).isInteractive && !isChangingConfigurations) finish()
        super.onStop()
    }

    /** Meldet den Takt ab. */
    override fun onDestroy() {
        unregisterReceiver(tick)
        open = false
        super.onDestroy()
    }

    /**
     * Wischen schließt die Uhr.
     *
     * @param event Ereignis vom System
     * @return true, Ereignis verbraucht
     */
    override fun onTouchEvent(event: MotionEvent): Boolean {
        if (event.action == MotionEvent.ACTION_DOWN) { downX = event.x; downY = event.y }
        if (event.action == MotionEvent.ACTION_UP && hypot(event.x - downX, event.y - downY) > ViewConfiguration.get(this).scaledTouchSlop * 4) finish()
        return true
    }

    /** Zustand für andere Teile der App. */
    companion object {
        /** Offen (auch bei ausgeschaltetem Bildschirm): dann legt sich die Sperrbildschirm-Karte nicht darüber. */
        var open = false
            private set
        /** Gerade im Vordergrund: Bildschirmzeit zählt nicht. */
        var visible = false
            private set
    }
}

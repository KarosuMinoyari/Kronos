/*
 * Activity, die die Karte über dem Sperrbildschirm zeigt.
 */
package de.oscar.tagesplan.lock

import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.daten.FeatureStore
import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.os.Build
import android.os.Bundle
import android.view.WindowManager
import androidx.activity.ComponentActivity
import androidx.activity.SystemBarStyle
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.viewModels
import androidx.compose.foundation.layout.Box
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.alarm.EveningReminder
import de.oscar.tagesplan.global.daten.DefaultPlan
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.daten.RatingStore
import de.oscar.tagesplan.global.daten.ShopStore
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevel
import de.oscar.tagesplan.global.logik.Evening
import de.oscar.tagesplan.global.logik.LockEffect
import de.oscar.tagesplan.global.logik.ShopState
import de.oscar.tagesplan.global.ui.cardPaint
import de.oscar.tagesplan.global.ui.rememberNow
import de.oscar.tagesplan.global.ui.theme.TagesplanTheme
import de.oscar.tagesplan.kueche.ui.MealSheet
import de.oscar.tagesplan.kueche.ui.MealUi
import de.oscar.tagesplan.quests.logik.NightRatingRules.nightAt
import de.oscar.tagesplan.quests.ui.NightRating
import java.time.LocalDate

/** Karte über dem Sperrbildschirm. Entsperrt der Nutzer, schließt sie sich von selbst. */
class LockCardActivity : ComponentActivity() {
    /** true = sichtbar; nur dann laufen Uhr und Animationen */
    private var shown by mutableStateOf(false)
    /** Plan des heutigen Tages */
    private var plan by mutableStateOf(DefaultPlan)
    /** Gestaltung der Karte */
    private var shop by mutableStateOf(ShopState())
    /** Aktiver Effekt; null = keiner */
    private var effect by mutableStateOf<LockEffect?>(null)
    /** Hintergrund-Stufe nach Streak */
    private var backgroundLevel by mutableStateOf(1)
    /** Abend-Wahl des Tages; null = keine */
    private var evening by mutableStateOf<Evening?>(null)
    /** Gewählte Variante; null = Standard */
    private var eveningChoice by mutableStateOf<String?>(null)
    private val meals: MealUi by viewModels()
    /** Entsperrt während einer offenen Eingabe (Galerie, Kamera): erst nach der Eingabe schließen, nicht mittendrin. */
    private var unlockedDuringInput = false

    private val unlockReceiver = object : BroadcastReceiver() {
        /**
         * Entsperren schließt die Karte, außer eine Eingabe läuft.
         *
         * @param context Android-Context
         * @param intent auslösender Intent
         */
        override fun onReceive(context: Context, intent: Intent) {
            if (meals.input.active) unlockedDuringInput = true else finish()
        }
    }

    /**
     * Richtet das Fenster über dem Sperrbildschirm ein.
     *
     * @param savedInstanceState gesicherter Zustand der Activity
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        if (Build.VERSION.SDK_INT >= 27) {
            setShowWhenLocked(true)
        } else {
            @Suppress("DEPRECATION")
            window.addFlags(WindowManager.LayoutParams.FLAG_SHOW_WHEN_LOCKED)
        }
        // Vollbild bis unter Status- und Navigationsleiste und in die Kamera-Aussparung; helle Symbole auf dunklem Grund.
        val bars = SystemBarStyle.dark(android.graphics.Color.TRANSPARENT)
        enableEdgeToEdge(statusBarStyle = bars, navigationBarStyle = bars)
        if (Build.VERSION.SDK_INT >= 28) {
            window.attributes.layoutInDisplayCutoutMode = WindowManager.LayoutParams.LAYOUT_IN_DISPLAY_CUTOUT_MODE_SHORT_EDGES
        }
        ContextCompat.registerReceiver(this, unlockReceiver, IntentFilter(Intent.ACTION_USER_PRESENT), ContextCompat.RECEIVER_NOT_EXPORTED)
        setContent {
            TagesplanTheme {
                Box {
                val now = rememberNow(shown)
                // Nach dem Entsperren mitten in der Eingabe: ist sie fertig, schließt sich die Karte.
                LaunchedEffect(Unit) { snapshotFlow { meals.input.active }.collect { active -> if (!active && unlockedDuringInput) finish() } }
                // Nachts: vorläufiges Rating des Tages, neu gerechnet je Minute und nach jedem Öffnen.
                // Ohne Küche keine Teller, kein Schieber, kein Snack-Knopf und kein leerer Platz dafür.
                val kitchenOn = remember(now) { FeatureStore(this@LockCardActivity).isOn(Feature.Kitchen) }
                val night = remember(now, meals.version, plan) {
                    val ratings = RatingStore(this@LockCardActivity)
                    nightAt(PlanStore(this@LockCardActivity).days(), now)?.takeIf { ratings.nightOn }?.let { NightRating(it.day, it.since, ratings.rate(it.day), ratings.streak.count) }
                }
                LockCard(
                    now, plan, shop.frameItem.id, cardPaint(shop.colorItem.id), motion = shown && shop.motion, fps = shop.fps,
                    backgroundId = shop.backgroundItem.id.takeIf { shop.backgroundOn }, backgroundLevel = backgroundLevel, frameLevel = shop.frameLevelOf(shop.frameItem.id), onDismiss = ::finish,
                    effect = effect, effectLevel = effect?.let(shop::effectLevelOf) ?: 1,
                    evening = evening, eveningChoice = eveningChoice,
                    onEvening = { name ->
                        EveningReminder.choose(this@LockCardActivity, LocalDate.now(), name)
                        loadPlan()
                    },
                    meals = meals.takeIf { kitchenOn },
                    night = night,
                )
                MealSheet(meals)
                }
            }
        }
    }

    /** Lädt Plan und Aussehen neu. */
    override fun onStart() {
        super.onStart()
        loadPlan()
        shop = ShopStore(this).load()
        // Vortag(e) bewerten, falls die App seitdem nicht offen war; die Stufe des Hintergrunds folgt der aktuellen Streak.
        val ratings = RatingStore(this).apply { catchUp() }
        effect = shop.activeEffect(LocalDate.now())
        backgroundLevel = backgroundLevel(ratings.streak.count)
        shown = true
        meals.dropStale()
        meals.version++ // in der App Abgehaktes neu lesen
    }

    /** Liest den Plan des Tages. */
    private fun loadPlan() {
        val plans = PlanStore(this)
        val today = LocalDate.now()
        plan = plans.forDay(today)
        evening = plans.week()?.dayOn(today)?.evening
        eveningChoice = plans.eveningChoice(today)
    }

    /** Merkt, dass die Karte nicht sichtbar ist. */
    override fun onStop() {
        shown = false
        super.onStop()
    }

    /** Meldet den Empfänger ab. */
    override fun onDestroy() {
        unregisterReceiver(unlockReceiver)
        super.onDestroy()
    }
}

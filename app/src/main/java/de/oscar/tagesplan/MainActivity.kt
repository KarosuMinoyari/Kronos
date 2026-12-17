package de.oscar.tagesplan

import android.content.Intent
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.data.QuestStore
import de.oscar.tagesplan.data.ShopStore
import de.oscar.tagesplan.data.TodoStore
import de.oscar.tagesplan.data.readImport
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.logic.ImportNotice
import de.oscar.tagesplan.logic.importShared
import de.oscar.tagesplan.ui.KronosApp
import de.oscar.tagesplan.ui.theme.TagesplanTheme

class MainActivity : ComponentActivity() {
    // Nur während die App sichtbar ist, läuft die Minuten-Aktualisierung.
    // Nicht "visible" nennen: kollidiert mit Activity.setVisible() (Build-Fehler).
    private var shown by mutableStateOf(false)
    // Ergebnis eines Imports über das Teilen-Menü; imported zählt hoch, damit die App Wochenplan und Aufgaben neu lädt.
    private var notice by mutableStateOf<ImportNotice?>(null)
    private var imported by mutableIntStateOf(0)
    private lateinit var planStore: PlanStore

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val questStore = QuestStore(this)
        planStore = PlanStore(this)
        // Dienst nach App-Start sicher laufen lassen, falls das System ihn beendet hat.
        LockCardService.sync(this)
        Alarm.sync(this)
        de.oscar.tagesplan.alarm.KitchenReminder.sync(this)
        de.oscar.tagesplan.alarm.EveningReminder.sync(this)
        de.oscar.tagesplan.alarm.RecapReminder.sync(this)
        // Nur beim ersten Start mit diesem Intent: nach Drehen (savedInstanceState) nicht nochmal importieren.
        if (savedInstanceState == null) {
            handleShare(intent)
            handleRecap(intent)
        }
        setContent {
            TagesplanTheme {
                KronosApp(
                    active = shown, questStore = questStore, planStore = planStore, shopStore = ShopStore(this),
                    notice = notice, onNoticeDone = { notice = null }, imported = imported,
                )
            }
        }
    }

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        handleShare(intent)
        handleRecap(intent)
    }

    private fun handleRecap(intent: Intent?) {
        if (intent?.getBooleanExtra(de.oscar.tagesplan.alarm.RecapReminder.OPEN_RECAP, false) == true) de.oscar.tagesplan.ui.RecapRequest.pending = true
    }

    /** Geteilte Datei (oder geteilter Text) direkt einlesen. Nur lokale Inhalte, nie Netz; die Datei wird nicht gespeichert. */
    private fun handleShare(intent: Intent?) {
        val bytes = when (intent?.action) {
            Intent.ACTION_VIEW -> intent.data?.let { readImport(this, it) }
            Intent.ACTION_SEND -> intent.stream()?.let { readImport(this, it) }
                ?: intent.getStringExtra(Intent.EXTRA_TEXT)?.toByteArray(Charsets.UTF_8)
            else -> return
        }
        val hadWeek = planStore.week() != null
        notice = importShared(bytes, hadWeek, planStore::importWeek, importTasks = TodoStore(this)::merge)
        if (notice?.error == false) {
            imported++
            LockCardService.refresh(this)
            Alarm.sync(this) // Block-Wecker des neuen Wochenplans
            de.oscar.tagesplan.alarm.EveningReminder.sync(this)
        }
    }

    private fun Intent.stream(): Uri? =
        if (Build.VERSION.SDK_INT >= 33) getParcelableExtra(Intent.EXTRA_STREAM, Uri::class.java)
        else @Suppress("DEPRECATION") getParcelableExtra(Intent.EXTRA_STREAM)

    override fun onStart() {
        super.onStart()
        shown = true
    }

    override fun onStop() {
        shown = false
        super.onStop()
    }
}

package de.oscar.tagesplan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.data.QuestStore
import de.oscar.tagesplan.data.ShopStore
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.ui.KronosApp
import de.oscar.tagesplan.ui.theme.TagesplanTheme

class MainActivity : ComponentActivity() {
    // Nur während die App sichtbar ist, läuft die Minuten-Aktualisierung.
    // Nicht "visible" nennen: kollidiert mit Activity.setVisible() (Build-Fehler).
    private var shown by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val questStore = QuestStore(this)
        val planStore = PlanStore(this)
        // Dienst nach App-Start sicher laufen lassen, falls das System ihn beendet hat.
        LockCardService.sync(this)
        Alarm.sync(this)
        de.oscar.tagesplan.alarm.KitchenReminder.sync(this)
        setContent {
            TagesplanTheme {
                KronosApp(active = shown, questStore = questStore, planStore = planStore, shopStore = ShopStore(this))
            }
        }
    }

    override fun onStart() {
        super.onStart()
        shown = true
    }

    override fun onStop() {
        shown = false
        super.onStop()
    }
}

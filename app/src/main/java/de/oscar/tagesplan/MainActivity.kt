package de.oscar.tagesplan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.oscar.tagesplan.data.QuestStore
import de.oscar.tagesplan.ui.KronosApp
import de.oscar.tagesplan.ui.theme.TagesplanTheme

class MainActivity : ComponentActivity() {
    // Nur während die App sichtbar ist, läuft die Minuten-Aktualisierung.
    // Nicht "visible" nennen: kollidiert mit Activity.setVisible() (Build-Fehler).
    private var shown by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        val store = QuestStore(this)
        setContent {
            TagesplanTheme {
                KronosApp(active = shown, store = store)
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

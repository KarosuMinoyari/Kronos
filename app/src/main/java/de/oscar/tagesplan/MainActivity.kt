package de.oscar.tagesplan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.oscar.tagesplan.ui.StartScreen
import de.oscar.tagesplan.ui.theme.TagesplanTheme

class MainActivity : ComponentActivity() {
    // Nur während die App sichtbar ist, läuft die Minuten-Aktualisierung.
    private var visible by mutableStateOf(false)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TagesplanTheme {
                StartScreen(active = visible)
            }
        }
    }

    override fun onStart() {
        super.onStart()
        visible = true
    }

    override fun onStop() {
        visible = false
        super.onStop()
    }
}

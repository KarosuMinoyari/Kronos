package de.oscar.tagesplan

import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import de.oscar.tagesplan.ui.StartScreen
import de.oscar.tagesplan.ui.theme.TagesplanTheme

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        enableEdgeToEdge()
        setContent {
            TagesplanTheme {
                StartScreen()
            }
        }
    }
}

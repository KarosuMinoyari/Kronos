package de.oscar.tagesplan.ui

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.logic.Feature
import de.oscar.tagesplan.logic.Features
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type

/** Name und was beim Ausschalten verschwindet. */
private val Feature.title get() = when (this) {
    Feature.Calendar -> "Kalender"
    Feature.Quests -> "Quests"
    Feature.Kitchen -> "Küche"
    Feature.Snacks -> "Snacks"
    Feature.Shop -> "Shop"
    Feature.Alarm -> "Wecker"
    Feature.LockCard -> "Sperrbildschirm-Karte"
}

private val Feature.offHint get() = when (this) {
    Feature.Calendar -> "Aus: kein Kalender-Tab und kein Baukasten zum Ziehen. Den Tagesplan bearbeitest du unter Optionen → Tagesplan."
    Feature.Quests -> "Aus: kein Quests-Tab (Extra-Quests, To-do-Liste, Rating, Streak). Punkte für Blöcke, Essen und Wecker gibt es weiter."
    Feature.Kitchen -> "Aus: kein Küche-Tab, keine Teller, Schieber und Snack-Knöpfe, kein Einkaufs-Hinweis, keine Erinnerung, kein Recap, keine Budget-Warnung. Der Wecker wiederholt dann nicht bis zum Frühstück."
    Feature.Snacks -> "Aus: kein Snack-Knopf auf Heute und der Karte. Eingetragene Snacks zählen weiter."
    Feature.Shop -> "Aus: kein Shop-Tab, keine Upgrades gegen Punkte. Gekauftes bleibt wählbar, Punkte sammeln sich weiter."
    Feature.Alarm -> "Aus: kein Wecker, kein Nap- und Probe-Wecker, keine Schlaf-Wertung, keine Kachel Wecker. Die Einstellungen dort bleiben."
    Feature.LockCard -> "Erscheint, wenn der Bildschirm ausgeht. Derselbe Schalter wie unter Optionen → Sperrbildschirm."
}

/**
 * Optionen → Funktionen (seit 1.45.0): ein Schalter je Funktion. Heute und Optionen gibt es immer, das Zahnrad führt
 * also immer hierher zurück. Snacks nur mit eingeschalteter Küche.
 */
@Composable
internal fun FeatureSettings(features: Features, onFeature: (Feature, Boolean) -> Unit) {
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
    Text(
        "Ausgeschaltete Funktionen verschwinden aus Tabs, Heute und der Karte; Erinnerungen und Wecker dazu ruhen. " +
            "Alle Daten bleiben, Einschalten stellt alles wieder her. Heute und Optionen gibt es immer.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp),
    )
    Feature.entries.forEach { f ->
        if (f == Feature.Snacks && !features.isOn(Feature.Kitchen)) return@forEach
        val on = features.isOn(f)
        SettingRow(
            label = f.title,
            hint = f.offHint,
            value = if (on) "AN" else "AUS",
            valueColor = if (on) BlockColors.Green else Ink.Tertiary,
            // Snacks gehört zur Küche: eingerückt darunter.
            modifier = (if (f == Feature.Snacks) Modifier.padding(start = 16.dp) else Modifier).toggleable(on, role = Role.Switch) { value ->
                onFeature(f, value)
                // Karte braucht wie unter Optionen → Sperrbildschirm Benachrichtigungen und „Über anderen Apps anzeigen“.
                if (f == Feature.LockCard && value) {
                    val notifyOk = Build.VERSION.SDK_INT < 33 ||
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
                    if (!notifyOk) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    if (!Settings.canDrawOverlays(context)) {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
                    }
                }
            },
        )
    }
}

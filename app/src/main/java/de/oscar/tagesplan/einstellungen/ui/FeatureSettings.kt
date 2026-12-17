/*
 * Seite Optionen → Funktionen: ein Schalter je Funktion (global/logik/Features).
 */
package de.oscar.tagesplan.einstellungen.ui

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
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.logik.Features
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink

/** Name der Funktion in der Liste. */
private val Feature.title get() = when (this) {
    Feature.Calendar -> "Kalender"
    Feature.Quests -> "Quests"
    Feature.Kitchen -> "Küche"
    Feature.Snacks -> "Snacks"
    Feature.Shop -> "Shop"
    Feature.Alarm -> "Wecker"
    Feature.LockCard -> "Sperrbildschirm-Karte"
    Feature.NightMode -> "Nachtmodus"
}

/** Kurzer Hinweis unter dem Schalter, null = keiner. */
private val Feature.offHint: String? get() = when (this) {
    Feature.Calendar -> "Den Tagesplan bearbeitest du dann unter Optionen → Tagesplan."
    Feature.Quests -> "Punkte für Blöcke, Essen und Wecker gibt es weiter."
    Feature.Kitchen -> "Ohne Küche wiederholt der Wecker nicht bis zum Frühstück."
    Feature.Snacks, Feature.Shop -> null
    Feature.Alarm -> "Ohne Wecker auch keine Schlaf-Wertung."
    Feature.LockCard -> "Erscheint, wenn der Bildschirm ausgeht."
    Feature.NightMode -> "Nachtuhr und App-Sperre."
}

/**
 * Ein Schalter je Funktion. Heute und Optionen gibt es immer, das Zahnrad führt also immer hierher zurück.
 * Snacks erscheinen nur mit eingeschalteter Küche.
 *
 * @param features Stand der Schalter
 * @param onFeature wird beim Umschalten aufgerufen
 */
@Composable
internal fun FeatureSettings(features: Features, onFeature: (Feature, Boolean) -> Unit) {
    val context = LocalContext.current
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {}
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
                // Die Karte braucht wie unter Optionen → Sperrbildschirm Benachrichtigungen und „Über anderen Apps anzeigen“.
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

/*
 * Einstellungen der Sperrbildschirm-Karte.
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
import androidx.compose.foundation.clickable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.global.daten.RatingStore
import de.oscar.tagesplan.global.daten.ViewStore
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.lock.LockCardService

/**
 * Schalter der Sperrbildschirm-Karte und Status ihrer Erlaubnisse.
 *
 * @param active true, solange der Bildschirm sichtbar ist
 */
@Composable
internal fun LockCardSection(active: Boolean) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(LockCardService.isEnabled(context)) }
    // Bei Rückkehr aus den Systemeinstellungen ([active] wird wieder true) neu prüfen.
    var recheck by remember { mutableIntStateOf(0) }
    val overlayOk = remember(active, recheck) { Settings.canDrawOverlays(context) }
    val notifyOk = remember(active, recheck) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { recheck++ }
    val openOverlay = { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
    val openAppInfo = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }

    val ratings = remember { RatingStore(context) }
    var night by remember { mutableStateOf(ratings.nightOn) }
    SettingRow(
        label = "Tages-Rating zum Schlafengehen",
        hint = "Ab der Schlafenszeit zeigt die Karte gedimmt das vorläufige Rating des Tages.",
        value = if (night) "AN" else "AUS",
        valueColor = if (night) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(night, role = Role.Switch) { on -> night = on; ratings.nightOn = on },
    )
    SettingRow(
        label = "Sperrbildschirm-Karte",
        hint = "Erscheint, wenn der Bildschirm ausgeht. Wischen schließt sie (Geste siehe unten).",
        value = if (enabled) "AN" else "AUS",
        valueColor = if (enabled) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(enabled, role = Role.Switch) { on ->
            enabled = on
            LockCardService.setEnabled(context, on)
            if (on && !notifyOk && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            if (on && !overlayOk) openOverlay()
        },
    )
    val view = remember { ViewStore(context) }
    var swipeUp by remember { mutableStateOf(view.lockSwipeUp) }
    SettingRow(
        label = "Karte schließen durch",
        hint = "Nach oben wischen oder zur Seite wischen. Gilt sofort für die Karte.",
        value = if (swipeUp) "NACH OBEN" else "ZUR SEITE",
        valueColor = Ink.Primary,
        modifier = Modifier.toggleable(swipeUp, role = Role.Switch) { on -> swipeUp = on; view.lockSwipeUp = on },
    )
    SettingRow(
        label = "Über anderen Apps anzeigen",
        hint = "Nötig, damit die Karte über dem Sperrbildschirm erscheint.",
        value = if (overlayOk) "OK" else "FEHLT",
        valueColor = if (overlayOk) BlockColors.Green else BlockColors.Red,
        modifier = Modifier.clickable(onClick = openOverlay),
    )
    SettingRow(
        label = "Benachrichtigungen",
        hint = "Zeigt Block und Restzeit dauerhaft an.",
        value = if (notifyOk) "OK" else "FEHLT",
        valueColor = if (notifyOk) BlockColors.Green else BlockColors.Red,
        modifier = Modifier.clickable {
            if (Build.VERSION.SDK_INT >= 33 && !notifyOk) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else openAppInfo()
        },
    )
    SettingRow(
        label = "Xiaomi / HyperOS",
        hint = "Unter App-Info → Weitere Berechtigungen: „Auf Sperrbildschirm anzeigen“ und „Pop-up-Fenster im Hintergrund öffnen“ erlauben. Autostart an, Akku „Keine Einschränkungen“.",
        value = "ÖFFNEN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable(onClick = openAppInfo),
    )
}

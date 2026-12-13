package de.oscar.tagesplan.lock

import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.ui.Label
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type

/** Schalter für die Sperrbildschirm-Karte; fragt die nötigen Erlaubnisse ab. */
@Composable
fun LockCardSetting(active: Boolean) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(LockCardService.isEnabled(context)) }
    // Neu prüfen, wenn die App wieder sichtbar wird (Rückkehr aus den Einstellungen).
    val overlayOk = remember(active) { Settings.canDrawOverlays(context) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { }
    val openOverlaySettings = {
        context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}")))
    }

    // Dienst nach App-Start sicher laufen lassen, falls er beendet wurde.
    LaunchedEffect(Unit) { if (enabled) LockCardService.setEnabled(context, true) }

    Column {
        Row(
            Modifier
                .fillMaxWidth()
                .heightIn(min = 48.dp)
                .toggleable(enabled, role = Role.Switch) { on ->
                    enabled = on
                    LockCardService.setEnabled(context, on)
                    if (on && Build.VERSION.SDK_INT >= 33 &&
                        ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED
                    ) {
                        askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
                    }
                    if (on && !Settings.canDrawOverlays(context)) openOverlaySettings()
                },
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Label("Sperrbildschirm-Karte")
            Spacer(Modifier.weight(1f))
            Label(if (enabled) "an" else "aus", color = if (enabled) Ink.Primary else Ink.Tertiary)
        }
        if (enabled && !overlayOk) {
            Text(
                "Erlaubnis „Über anderen Apps anzeigen“ fehlt. Tippen zum Erteilen.",
                style = Type.RowHint,
                color = Ink.Secondary,
                modifier = Modifier.clickable(onClick = openOverlaySettings).padding(vertical = 4.dp),
            )
        }
    }
}

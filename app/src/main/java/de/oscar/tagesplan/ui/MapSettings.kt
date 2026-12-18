package de.oscar.tagesplan.ui

import android.Manifest
import android.content.Intent
import android.net.Uri
import android.os.Build
import android.provider.OpenableColumns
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
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import de.oscar.tagesplan.data.PlaceStore
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.places.MapUnderlay
import de.oscar.tagesplan.places.OnlineTiles
import de.oscar.tagesplan.places.PlaceTracker
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.util.Locale

/** Fragt nach dem genauen Standort und startet danach die Aufzeichnung. */
@Composable
internal fun rememberLocationRequest(onResult: () -> Unit = {}): () -> Unit {
    val context = LocalContext.current
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        LockCardService.sync(context)
        onResult()
    }
    return { launcher.launch(arrayOf(Manifest.permission.ACCESS_FINE_LOCATION, Manifest.permission.ACCESS_COARSE_LOCATION)) }
}

/** Optionen → Karte (seit 1.52.0): Aufzeichnung, Erlaubnisse, Kartenbild, Löschen. */
@Composable
internal fun MapSettings(active: Boolean) {
    val context = LocalContext.current
    val store = remember { PlaceStore.get(context) }
    val underlay = remember { MapUnderlay.get(context) }
    val scope = rememberCoroutineScope()
    var recheck by remember { mutableIntStateOf(0) }
    val fine = remember(active, recheck) { PlaceTracker.hasFineLocation(context) }
    val background = remember(active, recheck) { PlaceTracker.hasBackground(context) }
    var recording by remember { mutableStateOf(store.recording) }
    var underlayName by remember { mutableStateOf(underlay.name) }
    var online by remember { mutableStateOf(OnlineTiles.isOn(context)) }
    var underlayNote by remember { mutableStateOf<String?>(null) }
    var stats by remember { mutableIntStateOf(0) }
    val askLocation = rememberLocationRequest { recheck++ }
    val askBackground = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) {
        recheck++
        LockCardService.sync(context)
    }
    val openAppInfo = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val fileName = context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { c ->
            if (c.moveToFirst()) c.getString(0)?.substringBeforeLast('.') else null
        }
        underlayNote = "Wird geladen …"
        scope.launch {
            val error = withContext(Dispatchers.IO) { underlay.import(context, uri, fileName) }
            underlayName = underlay.name
            underlayNote = error
        }
    }

    SettingRow(
        label = "Aufzeichnen",
        value = if (recording) "AN" else "AUS",
        valueColor = if (recording) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(recording, role = Role.Switch) { on ->
            recording = on
            store.recording = on
            if (on && !fine) askLocation()
            LockCardService.sync(context)
        },
    )
    SettingRow(
        label = "Standort",
        hint = "Genau, sonst ist jeder Punkt Kilometer daneben.",
        value = if (fine) "OK" else "FEHLT",
        valueColor = if (fine) BlockColors.Green else BlockColors.Red,
        modifier = Modifier.clickable { if (fine) openAppInfo() else askLocation() },
    )
    if (Build.VERSION.SDK_INT >= 29) {
        SettingRow(
            label = "Im Hintergrund",
            hint = "„Immer erlauben“: sonst zeichnet die Karte nach einem Neustart nicht auf.",
            value = if (background) "OK" else "FEHLT",
            valueColor = if (background) BlockColors.Green else BlockColors.Red,
            modifier = Modifier.clickable {
                when {
                    !fine -> askLocation()
                    !background -> askBackground.launch(Manifest.permission.ACCESS_BACKGROUND_LOCATION)
                    else -> openAppInfo()
                }
            },
        )
    }
    SettingRow(
        label = "Xiaomi / HyperOS",
        hint = "Autostart an, Akku „Keine Einschränkungen“, sonst beendet das System die Aufzeichnung.",
        value = "",
        valueColor = Ink.Tertiary,
        modifier = Modifier.clickable { openAppInfo() },
    )

    SettingRow(
        label = "Online-Karte",
        hint = "Straßenkarte von OpenStreetMap, geladen nur für den Ausschnitt, den du ansiehst. Der OSM-Server sieht dabei deine " +
            "IP-Adresse und den Ausschnitt. Angesehenes bleibt 7 Tage im Zwischenspeicher (höchstens 30 MB" +
            (if (online) ", jetzt ${OnlineTiles.diskBytes(context) / (1024 * 1024)} MB" else "") + "), Ausschalten löscht ihn.",
        value = if (online) "AN" else "AUS",
        valueColor = if (online) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(online, role = Role.Switch) { on ->
            online = on
            OnlineTiles.setOn(context, on)
        },
    )
    SettingRow(
        label = "Kartenbild",
        hint = underlayNote ?: when {
            online && underlayName != null -> "Nur ohne Online-Karte zu sehen."
            underlayName == null -> "Rasterkarte als MBTiles-Datei (z. B. aus QGIS exportiert). Liegt dann unter der Karte, ohne Netz."
            else -> null
        },
        value = underlayName?.uppercase() ?: "LADEN",
        valueColor = if (underlayName != null) Ink.Primary else Ink.Secondary,
        modifier = Modifier.clickable { pick.launch(arrayOf("*/*")) },
    )
    if (underlayName != null) {
        ConfirmRow(
            label = "Kartenbild entfernen",
            detail = "",
            confirmText = "Nochmal tippen.",
            onConfirm = {
                underlay.remove()
                underlayName = null
                underlayNote = null
            },
        )
    }

    val count = remember(stats) { store.count() }
    val area = remember(stats) { store.areaKm2() }
    ConfirmRow(
        label = "Alle Orte löschen",
        detail = "${String.format(Locale.GERMAN, "%,d", count)} · ${String.format(Locale.GERMAN, "%.1f", area)} km²",
        confirmText = "Alle besuchten Orte unwiderruflich löschen? Nochmal tippen.",
        onConfirm = {
            store.clear()
            stats++
        },
    )
}

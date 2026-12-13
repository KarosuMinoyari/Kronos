package de.oscar.tagesplan.ui

import android.Manifest
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioManager
import android.net.Uri
import android.os.Build
import android.os.PowerManager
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
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmKind
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.logic.WAKE_FULL_MINUTES
import de.oscar.tagesplan.logic.WAKE_HALF_MINUTES
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.wakeBlock
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale

private val DAY = DateTimeFormatter.ofPattern("EE", Locale.GERMAN)

/** Optionen → Wecker: Notbremse, nächster Wecker, Probe in 1 Minute, Status aller nötigen Erlaubnisse. */
@Composable
internal fun AlarmSection(active: Boolean, plan: List<PlanBlock>) {
    val context = LocalContext.current
    val store = remember { AlarmStore(context) }
    var enabled by remember { mutableStateOf(store.enabled) }
    var recheck by remember { mutableIntStateOf(0) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { recheck++ }
    val status = remember(active, recheck, enabled, plan) { AlarmStatus.of(context) }
    val next = remember(active, recheck, enabled, plan) { Alarm.next(context) }
    val wake = wakeBlock(plan)

    SettingRow(
        label = "Wecker",
        hint = when {
            wake == null -> "Kein Block „Aufstehen“ im Plan: es gibt keine Weckzeit."
            else -> "Klingelt zu Beginn von „${wake.title}“ (${formatClock(wake.start)}) und alle 10 Minuten wieder, bis Frühstück abgehakt ist. " +
                "Aus = sofort Ruhe."
        },
        value = if (enabled) "AN" else "AUS",
        valueColor = if (enabled) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(enabled, role = Role.Switch) { on ->
            enabled = on
            store.enabled = on
            if (!on) store.repeatAt = null
            Alarm.sync(context)
            LockCardService.sync(context) // Dienst erfasst die Bildschirmzeit für die Schlaf-Wertung
            if (on && !status.notifications && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
        },
    )
    SettingRow(
        label = "Nächster Wecker",
        hint = "Aufstehen: alle Punkte bis $WAKE_FULL_MINUTES Min nach dem Wecker, die Hälfte bis $WAKE_HALF_MINUTES. " +
            "Schlafzeit: jede Minute Bildschirm zieht ab, ab 60 Min gibt es 0 (bis 1 Min am Stück zählt nicht).",
        value = next?.let { (at, kind) ->
            val label = when (kind) { AlarmKind.Wake -> ""; AlarmKind.Repeat -> "WDH "; AlarmKind.Test -> "PROBE " }
            "$label${DAY.format(at).uppercase()} ${formatClock(at.toLocalTime())}"
        } ?: "–",
        valueColor = if (next != null) Ink.Primary else Ink.Tertiary,
    )
    SettingRow(
        label = "Probe-Wecker in 1 Minute",
        hint = "Testet Ton, Vollbild und Sperrbildschirm. Bildschirm ausschalten und warten. Ohne Punkte, ohne Wiederholung.",
        value = "TESTEN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable {
            store.testAt = LocalDateTime.now().plusMinutes(1).withSecond(0).withNano(0).let { if (it.isAfter(LocalDateTime.now().plusSeconds(20))) it else it.plusMinutes(1) }
            Alarm.sync(context)
            recheck++
        },
    )
    val appInfo = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }
    PermissionRow("Wecker und Erinnerungen", "Für pünktliches Klingeln auch im Tiefschlaf.", status.exact) {
        if (Build.VERSION.SDK_INT >= 31) context.startActivity(Intent(Settings.ACTION_REQUEST_SCHEDULE_EXACT_ALARM, Uri.parse("package:${context.packageName}"))) else appInfo()
    }
    PermissionRow("Benachrichtigungen", "Ohne sie erscheint der Wecker nicht.", status.notifications) {
        if (Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else appInfo()
    }
    PermissionRow("Vollbild-Benachrichtigungen", "Damit der Wecker über dem Sperrbildschirm aufgeht.", status.fullScreen) {
        if (Build.VERSION.SDK_INT >= 34) context.startActivity(Intent(Settings.ACTION_MANAGE_APP_USE_FULL_SCREEN_INTENT, Uri.parse("package:${context.packageName}"))) else appInfo()
    }
    PermissionRow("Akku ohne Einschränkungen", "Sonst kann das System Wecker und Schlaf-Erfassung beenden. Dort „Nicht optimieren“ bzw. „Keine Einschränkungen“.", status.battery) {
        context.startActivity(Intent(Settings.ACTION_IGNORE_BATTERY_OPTIMIZATION_SETTINGS))
    }
    PermissionRow("Wecker-Lautstärke", "Steht sie auf 0, bleibt der Wecker stumm (nur Vibration).", status.volume) {
        context.startActivity(Intent(Settings.ACTION_SOUND_SETTINGS))
    }
    SettingRow(
        label = "Xiaomi / HyperOS",
        hint = "App-Info → Weitere Berechtigungen: „Auf Sperrbildschirm anzeigen“, „Pop-up-Fenster im Hintergrund öffnen“ und " +
            "„Vollbild-Benachrichtigungen“ erlauben. Autostart an, Akku „Keine Einschränkungen“. Grenze: HyperOS beendet Apps trotzdem " +
            "manchmal; dann klingelt der Wecker zu spät oder nur als Benachrichtigung. Am Anfang einen zweiten Wecker stellen und mit dem Probe-Wecker testen.",
        value = "ÖFFNEN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable(onClick = appInfo),
    )
}

@Composable
private fun PermissionRow(label: String, hint: String, ok: Boolean, onClick: () -> Unit) {
    SettingRow(
        label = label,
        hint = hint,
        value = if (ok) "OK" else "FEHLT",
        valueColor = if (ok) BlockColors.Green else BlockColors.Red,
        modifier = Modifier.clickable(onClick = onClick),
    )
}

private data class AlarmStatus(val exact: Boolean, val notifications: Boolean, val fullScreen: Boolean, val battery: Boolean, val volume: Boolean) {
    companion object {
        fun of(context: Context) = AlarmStatus(
            exact = Alarm.canExact(context),
            notifications = Build.VERSION.SDK_INT < 33 ||
                ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED,
            fullScreen = Build.VERSION.SDK_INT < 34 || context.getSystemService(NotificationManager::class.java).canUseFullScreenIntent(),
            battery = context.getSystemService(PowerManager::class.java).isIgnoringBatteryOptimizations(context.packageName),
            volume = context.getSystemService(AudioManager::class.java).getStreamVolume(AudioManager.STREAM_ALARM) > 0,
        )
    }
}

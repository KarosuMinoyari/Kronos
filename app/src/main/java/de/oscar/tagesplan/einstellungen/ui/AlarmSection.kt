/*
 * Optionen → Wecker.
 */
package de.oscar.tagesplan.einstellungen.ui

import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.logik.WakeRules.nextWakeTime
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_TITLE
import android.Manifest
import android.app.Activity
import android.app.NotificationManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.media.AudioAttributes
import android.media.AudioManager
import android.media.RingtoneManager
import android.net.Uri
import android.os.Build
import android.os.Handler
import android.os.Looper
import android.os.PowerManager
import android.provider.OpenableColumns
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.Slider
import androidx.compose.material3.SliderDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmKind
import de.oscar.tagesplan.alarm.AlarmService
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.logik.AlarmTones.MIN_ALARM_VOLUME
import de.oscar.tagesplan.global.logik.AlarmTones.effectiveTone
import de.oscar.tagesplan.global.logik.AlarmTones.storedTone
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.WakeRules.SNOOZE_MINUTES
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_FULL_MINUTES
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_HALF_MINUTES
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_SHIFT_MAX
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_SHIFT_MIN
import de.oscar.tagesplan.global.logik.WakeRules.WAKE_SHIFT_STEP
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.lock.LockCardService
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.Locale
import kotlin.math.roundToInt

/** Kurzer Wochentag für den nächsten Wecker */
private val DAY = DateTimeFormatter.ofPattern("EE", Locale.GERMAN)

/**
 * Optionen → Wecker: Notbremse, nächster Wecker, Probe in 1 Minute, Status aller nötigen Erlaubnisse.
 *
 * @param active true, solange der Bildschirm sichtbar ist
 * @param plan Blöcke des Tagesplans
 */
@Composable
internal fun AlarmSection(active: Boolean, plan: List<PlanBlock>) {
    val context = LocalContext.current
    val store = remember { AlarmStore(context) }
    // Schalter „Wecker“
    var enabled by remember { mutableStateOf(store.enabled) }
    var recheck by remember { mutableIntStateOf(0) }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { recheck++ }
    val status = remember(active, recheck, enabled, plan) { AlarmStatus.of(context) }
    val next = remember(active, recheck, enabled, plan) { Alarm.next(context) }
    // Nächste Weckzeit nach dem Plan des jeweiligen Tages; gilt auch bei ausgeschaltetem Wecker.
    // Verschiebung der Weckzeit gegenüber „Aufstehen“ in Minuten (negativ = früher)
    var shift by remember { mutableIntStateOf(store.wakeShift) }
    val nextWake = remember(active, recheck, plan, shift) { nextWakeTime(PlanStore(context).templates(), LocalDateTime.now(), shift) }
    val wake = nextWake?.let { "„$WAKE_TITLE“ des Tages (Wochenplan und Daten zählen), als Nächstes ${DAY.format(it)} ${formatClock(it.toLocalTime())}" }

    SettingRow(
        label = "Wecker",
        hint = when {
            wake == null -> "Kein Block „Aufstehen“ im Plan (auch nicht im Wochenplan): es gibt keine Weckzeit."
            !Alarm.repeats(context) -> "Klingelt zu $wake. Ohne Küche keine Wiederholung: „Aufstehen“ beendet ihn."
            else -> "Klingelt zu $wake und alle $SNOOZE_MINUTES Minuten wieder, bis Frühstück abgehakt ist."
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
    // Weckzeit verschieben: gilt für Klingeln und Aufsteh-Punkte
    Column(Modifier.padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Weckzeit verschieben", style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
            Text(
                when { shift == 0 -> "0 Min"; shift > 0 -> "+$shift Min"; else -> "$shift Min" },
                style = Type.Clock,
                color = Ink.Primary,
            )
        }
        Text(
            "Gegenüber dem Beginn von „$WAKE_TITLE“. Plus = später klingeln, Minus = früher. Auch die Aufsteh-Punkte zählen ab der neuen Weckzeit.",
            style = Type.RowHint,
            color = Ink.Tertiary,
        )
        Slider(
            value = shift.toFloat(),
            onValueChange = { shift = it.roundToInt() },
            onValueChangeFinished = {
                store.wakeShift = shift
                shift = store.wakeShift
                Alarm.sync(context)
                recheck++
            },
            valueRange = WAKE_SHIFT_MIN.toFloat()..WAKE_SHIFT_MAX.toFloat(),
            steps = (WAKE_SHIFT_MAX - WAKE_SHIFT_MIN) / WAKE_SHIFT_STEP - 1,
            colors = SliderDefaults.colors(
                thumbColor = Ink.Primary,
                activeTrackColor = Ink.Primary,
                inactiveTrackColor = Ink.Track,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.semantics { contentDescription = "Weckzeit verschieben" },
        )
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    SettingRow(
        label = "Nächster Wecker",
        hint = "Aufstehen: alle Punkte bis $WAKE_FULL_MINUTES Min nach dem Wecker, die Hälfte bis $WAKE_HALF_MINUTES. " +
            "Schlafzeit: jede Minute Bildschirm zieht ab, ab 60 Min gibt es 0 (bis 1 Min am Stück zählt nicht).",
        value = next?.let { (at, kind) ->
            val label = when (kind) { AlarmKind.Wake -> ""; AlarmKind.Repeat -> "WDH "; AlarmKind.Test -> "PROBE "; AlarmKind.BlockEnd -> "NAP " }
            "$label${DAY.format(at).uppercase()} ${formatClock(at.toLocalTime())}"
        } ?: "–",
        valueColor = if (next != null) Ink.Primary else Ink.Tertiary,
    )
    // Gewählter Weckton; null = Standard des Handys
    var tone by remember { mutableStateOf(store.tone) }
    // Anzeigename des gewählten Tons
    var toneName by remember { mutableStateOf(store.toneName) }
    val toneOk = remember(tone, active, recheck) { effectiveTone(tone) { canRead(context, it) } != null }
    val choose = { uri: String?, name: String? ->
        // Alte Leseberechtigung einer eigenen Datei freigeben (bei Systemtönen gibt es keine: Fehler egal).
        tone?.takeIf { it != uri }?.let { old -> runCatching { context.contentResolver.releasePersistableUriPermission(Uri.parse(old), Intent.FLAG_GRANT_READ_URI_PERMISSION) } }
        tone = uri; toneName = name
        store.tone = uri; store.toneName = name
    }
    val pickSystem = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode != Activity.RESULT_OK) return@rememberLauncherForActivityResult
        @Suppress("DEPRECATION")
        val picked = result.data?.getParcelableExtra<Uri>(RingtoneManager.EXTRA_RINGTONE_PICKED_URI)
        val saved = storedTone(picked?.toString(), Settings.System.DEFAULT_ALARM_ALERT_URI.toString())
        choose(saved, saved?.let { runCatching { RingtoneManager.getRingtone(context, Uri.parse(it))?.getTitle(context) }.getOrNull() })
    }
    val pickFile = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        // Dauerhaft lesbar machen, sonst darf der Wecker die Datei nach einem Neustart nicht mehr öffnen.
        runCatching { context.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION) }
        choose(uri.toString(), displayName(context, uri))
        previewTone(context, uri)
    }
    SettingRow(
        label = "Weckton",
        hint = when {
            tone == null -> "Standard-Weckton des Handys."
            !toneOk -> "„${toneName ?: "Gewählter Ton"}“ ist nicht mehr verfügbar: es klingelt der Standard-Weckton."
            else -> "„${toneName ?: "Eigener Ton"}“"
        },
        value = if (tone == null || !toneOk) "STANDARD" else "EIGEN",
        valueColor = if (tone != null && !toneOk) BlockColors.Red else Ink.Secondary,
        modifier = Modifier.clickable {
            pickSystem.launch(
                Intent(RingtoneManager.ACTION_RINGTONE_PICKER)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TYPE, RingtoneManager.TYPE_ALARM)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_TITLE, "Weckton")
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_DEFAULT, true)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_DEFAULT_URI, Settings.System.DEFAULT_ALARM_ALERT_URI)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_SHOW_SILENT, false)
                    .putExtra(RingtoneManager.EXTRA_RINGTONE_EXISTING_URI, tone?.let(Uri::parse) ?: Settings.System.DEFAULT_ALARM_ALERT_URI),
            )
        },
    )
    SettingRow(
        label = "Eigene Audiodatei",
        value = "WÄHLEN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable { pickFile.launch(arrayOf("audio/*")) },
    )
    // Lautstärke: Anteil an der System-Alarmlautstärke; beim Loslassen speichern und kurz vorspielen.
    var volume by remember { mutableFloatStateOf(store.volume.toFloat()) }
    Column(Modifier.padding(vertical = 14.dp)) {
        Row(verticalAlignment = Alignment.CenterVertically) {
            Text("Lautstärke", style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
            Text("${volume.roundToInt()} %", style = Type.Clock, color = Ink.Primary)
        }
        Text(
            "Anteil an der Wecker-Lautstärke des Handys. Startet leise und erreicht diesen Wert nach 1 Minute." +
                if (!status.volume) " Achtung: Die Wecker-Lautstärke des Handys steht auf 0." else "",
            style = Type.RowHint,
            color = if (status.volume) Ink.Tertiary else BlockColors.Red,
        )
        Slider(
            value = volume,
            onValueChange = { volume = it },
            onValueChangeFinished = {
                store.volume = volume.roundToInt()
                volume = store.volume.toFloat()
                AlarmService.playSample(context, store.volume)
            },
            valueRange = MIN_ALARM_VOLUME.toFloat()..100f,
            steps = (100 - MIN_ALARM_VOLUME) / 5 - 1, // 5-%-Schritte
            colors = SliderDefaults.colors(
                thumbColor = Ink.Primary,
                activeTrackColor = Ink.Primary,
                inactiveTrackColor = Ink.Track,
                activeTickColor = Color.Transparent,
                inactiveTickColor = Color.Transparent,
            ),
            modifier = Modifier.semantics { contentDescription = "Wecker-Lautstärke" },
        )
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    // Schalter „Nap-Wecker“
    var nap by remember { mutableStateOf(store.napEnabled) }
    SettingRow(
        label = "Nap-Wecker",
        hint = "Klingelt am Ende von Blöcken, die in der Wochenplan-Vorlage „wecker“: true haben. Ohne Punkte, ohne Wiederholung.",
        value = if (nap) "AN" else "AUS",
        valueColor = if (nap) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(nap, role = Role.Switch) { on ->
            nap = on
            store.napEnabled = on
            Alarm.sync(context)
            recheck++
        },
    )
    SettingRow(
        label = "Probe-Wecker in 1 Minute",
        hint = "Bildschirm ausschalten und warten.",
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
    PermissionRow("Wecker-Lautstärke des Handys", "Systemwert für alle Wecker. Steht er auf 0, bleibt der Wecker stumm (nur Vibration). Der Regler oben ist der Anteil davon.", status.volume) {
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

/**
 * Prüft, ob die Audiodatei noch lesbar ist.
 *
 * @param context Android-Context
 * @param uri Adresse der Datei
 * @return true, wenn lesbar
 */
private fun canRead(context: Context, uri: String) =
    runCatching { context.contentResolver.openAssetFileDescriptor(Uri.parse(uri), "r")?.use { true } ?: false }.getOrDefault(false)

/**
 * Liest den Anzeigenamen einer Datei.
 *
 * @param context Android-Context
 * @param uri Adresse der Datei
 * @return Name oder null
 */
private fun displayName(context: Context, uri: Uri): String? = runCatching {
    context.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)?.use { if (it.moveToFirst()) it.getString(0) else null }
}.getOrNull()

/**
 * Eigene Datei nach der Auswahl 4 Sekunden über den Wecker-Kanal vorspielen (Systemtöne spielt die Auswahl selbst vor).
 *
 * @param context Android-Context
 * @param uri Adresse der Datei
 */
private fun previewTone(context: Context, uri: Uri) {
    val ringtone = RingtoneManager.getRingtone(context, uri) ?: return
    ringtone.audioAttributes = AudioAttributes.Builder().setUsage(AudioAttributes.USAGE_ALARM).build()
    runCatching { ringtone.play() }
    Handler(Looper.getMainLooper()).postDelayed({ ringtone.stop() }, 4000)
}

/**
 * Zeile für eine Erlaubnis mit Status.
 *
 * @param label Beschriftung
 * @param hint kurzer Hinweistext
 * @param ok true = erfüllt
 * @param onClick wird beim Antippen aufgerufen
 */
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

/**
 * Stand aller Erlaubnisse, die der Wecker braucht.
 *
 * @property exact Erlaubnis für genaue Wecker
 * @property notifications Erlaubnis für Benachrichtigungen
 * @property fullScreen Erlaubnis für Vollbild-Benachrichtigungen
 * @property battery Akku ohne Einschränkungen
 * @property volume Lautstärke (0 bis 1)
 */
private data class AlarmStatus(val exact: Boolean, val notifications: Boolean, val fullScreen: Boolean, val battery: Boolean, val volume: Boolean) {
    /** Erzeugt den Stand. */
    companion object {
        /**
         * Fragt alle Erlaubnisse ab.
         *
         * @param context Android-Context
         * @return aktueller Stand
         */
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

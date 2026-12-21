/*
 * Einstellungen des Nachtmodus (Oberfläche).
 */
package de.oscar.tagesplan.nachtmodus.ui

import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.clickable
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.toggleable
import androidx.compose.material3.AlertDialog
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanCodec.parseClock
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.nachtmodus.daten.NightStore
import de.oscar.tagesplan.nachtmodus.daten.exceptionApps
import de.oscar.tagesplan.nachtmodus.logik.NightClock
import de.oscar.tagesplan.nachtmodus.logik.NightMode
import de.oscar.tagesplan.nachtmodus.logik.NightPermission
import de.oscar.tagesplan.nachtmodus.logik.NightPermissions
import de.oscar.tagesplan.nachtmodus.logik.nightEnd
import de.oscar.tagesplan.night.AppLockService
import java.time.LocalTime

/**
 * Optionen → Nachtmodus: Nachtuhr und App-Sperre getrennt, Zeiten, Erlaubnisse, Ausnahmen.
 *
 * @param active true, solange der Bildschirm sichtbar ist
 */
@Composable
internal fun NightSection(active: Boolean) {
    val context = LocalContext.current
    val store = remember { NightStore(context) }
    // Schalter Nachtuhr
    var clockOn by remember { mutableStateOf(store.clockOn) }
    // Schalter App-Sperre
    var lockOn by remember { mutableStateOf(store.lockOn) }
    // Offene Nachfrage zu einer Erlaubnis
    var ask by remember { mutableStateOf<Ask?>(null) }
    // Bei Rückkehr aus den Systemeinstellungen ([active] wird wieder true) neu prüfen.
    val overlayOk = remember(active) { Settings.canDrawOverlays(context) }
    val accessOk = remember(active) { AppLockService.isEnabled(context) }
    val popupOk = remember(active) { XiaomiPermissions.backgroundPopupAllowed(context) }
    val missing = NightPermissions.missing(clockOn, overlayOk, XiaomiPermissions.isXiaomi(), popupOk)
    val end = remember { formatClock(nightEnd(context)) }
    val appInfo = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }

    if (missing.isNotEmpty()) {
        PermissionWarning(
            missing = missing,
            onFix = { first ->
                if (first == NightPermission.Overlay) ask = Ask.Overlay else XiaomiPermissions.openPermissionPage(context)
            },
        )
    }
    SettingRow(
        label = "Nachtuhr",
        hint = "Große gedimmte Uhr auf Schwarz, Bildschirm bleibt an, Farbe = deine Rahmenfarbe. Wischen schließt sie. Endet um $end (Aufstehen).",
        value = if (clockOn) "AN" else "AUS",
        valueColor = if (clockOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(clockOn, role = Role.Switch) { on ->
            clockOn = on
            store.clockOn = on
            NightClock.sync(context)
            if (on && !overlayOk) ask = Ask.Overlay
            if (on) NightClock.showNow(context)
        },
    )
    TimeField("Uhr ab", store.clockFrom) { store.clockFrom = it; NightClock.sync(context) }
    // Helligkeit der Uhr in Prozent
    var brightness by remember { mutableStateOf(store.clockBrightness) }
    SettingRow(
        label = "Helligkeit der Uhr",
        hint = "Der Bildschirm bleibt an, solange die Uhr offen ist. Antippen wechselt die Helligkeit.",
        value = "$brightness %",
        valueColor = Ink.Primary,
        modifier = Modifier.clickable {
            brightness = NightMode.nextBrightness(brightness)
            store.clockBrightness = brightness
        },
    )

    SettingRow(
        label = "App-Sperre",
        hint = "Sperrt bis $end alle Apps außer Telefon, Wecker und Notruf.",
        value = if (lockOn) "AN" else "AUS",
        valueColor = if (lockOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(lockOn, role = Role.Switch) { on ->
            lockOn = on
            store.lockOn = on
            if (on && !accessOk) ask = Ask.Accessibility
            else if (on && !overlayOk) ask = Ask.Overlay
        },
    )
    TimeField("Sperre ab", store.lockFrom) { store.lockFrom = it }

    SettingRow(
        label = "Über anderen Apps anzeigen",
        hint = "Nötig, damit die Uhr von selbst aufgeht.",
        value = if (overlayOk) "OK" else "FEHLT",
        valueColor = if (overlayOk) BlockColors.Green else BlockColors.Red,
        modifier = Modifier.clickable { ask = Ask.Overlay },
    )
    SettingRow(
        label = "Bedienungshilfe",
        hint = "Nötig für die App-Sperre.",
        value = if (accessOk) "OK" else "FEHLT",
        valueColor = if (accessOk) BlockColors.Green else BlockColors.Red,
        modifier = Modifier.clickable { ask = Ask.Accessibility },
    )
    SettingRow(
        label = "Xiaomi / HyperOS",
        hint = "App-Info: „Auf Sperrbildschirm anzeigen“ und „Pop-up-Fenster im Hintergrund öffnen“ erlauben, Autostart an, Akku „Keine Einschränkungen“.",
        value = when (popupOk) { true -> "OK"; false -> "FEHLT"; null -> "ÖFFNEN" },
        valueColor = when (popupOk) { true -> BlockColors.Green; false -> BlockColors.Red; null -> Ink.Secondary },
        modifier = Modifier.clickable { if (XiaomiPermissions.isXiaomi()) XiaomiPermissions.openPermissionPage(context) else appInfo() },
    )

    Spacer(Modifier.height(28.dp))
    Label("Immer offen: Telefon, Wecker, Notruf")
    val names = remember {
        val pm = context.packageManager
        exceptionApps(context).mapNotNull { pkg -> runCatching { "${pm.getApplicationLabel(pm.getApplicationInfo(pkg, 0))}  ($pkg)" }.getOrNull() }.sorted()
    }
    names.forEach { Text(it, style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 6.dp)) }
    Text(
        "Außerdem offen, damit das Handy bedienbar bleibt: Kronos, Startbildschirm, Tastatur, Statusleiste. " +
            "Die System-Einstellungen sind nachts gesperrt; die Sperre schaltest du hier in Kronos ab.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 10.dp),
    )

    ask?.let { what ->
        val overlay = what == Ask.Overlay
        AlertDialog(
            onDismissRequest = { ask = null },
            containerColor = Ink.Surface,
            title = { Text(if (overlay) "Über anderen Apps anzeigen" else "Bedienungshilfe", color = Ink.Primary) },
            text = {
                Text(
                    if (overlay) "Damit die Nachtuhr zur eingestellten Zeit von selbst aufgehen darf, braucht Kronos diese Erlaubnis. Im nächsten Bildschirm Kronos einschalten."
                    else "Damit Kronos nachts gesperrte Apps abfangen kann, muss es sehen, welche App gerade vorn ist. Es liest keine Inhalte, speichert nichts und sendet nichts.\n\n" +
                        "Im nächsten Bildschirm: Installierte Apps → Kronos → einschalten.\n\n" +
                        "Ist der Schalter grau: App-Info von Kronos → ⋮ oben rechts → „Eingeschränkte Einstellungen zulassen“, dann nochmal.",
                    color = Ink.Secondary,
                )
            },
            confirmButton = {
                TextButton(onClick = {
                    ask = null
                    context.startActivity(
                        if (overlay) Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))
                        else Intent(Settings.ACTION_ACCESSIBILITY_SETTINGS),
                    )
                }) { Text("Zu den Einstellungen", color = Ink.Primary) }
            },
            dismissButton = {
                if (overlay) TextButton(onClick = { ask = null }) { Text("Später", color = Ink.Secondary) }
                else TextButton(onClick = { ask = null; appInfo() }) { Text("App-Info", color = Ink.Secondary) }
            },
        )
    }
}

/**
 * Roter Hinweis oben in den Optionen: nennt die fehlenden Erlaubnisse und führt zur ersten davon.
 *
 * @param missing fehlende Erlaubnisse, nicht leer
 * @param onFix wird mit der ersten fehlenden Erlaubnis aufgerufen, wenn man „Beheben“ tippt
 */
@Composable
private fun PermissionWarning(missing: List<NightPermission>, onFix: (NightPermission) -> Unit) {
    Column(
        Modifier
            .padding(bottom = 14.dp)
            .fillMaxWidth()
            .background(Ink.Surface)
            .clickable { onFix(missing.first()) }
            .padding(14.dp),
    ) {
        Text("Nachtuhr geht abends nicht von selbst auf", style = Type.RowTitle, color = BlockColors.Red)
        Text(
            "Es fehlt: " + missing.joinToString(" und ") { "„${it.title}“" } + ". Tippen öffnet die passende Einstellung.",
            style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 6.dp),
        )
    }
}

/** Erlaubnis, nach der gefragt wird. */
private enum class Ask { Overlay, Accessibility }

/**
 * Speichert, sobald eine vollständige Uhrzeit (HH:MM) dasteht.
 *
 * @param label Beschriftung
 * @param initial Ausgangswert beim Öffnen
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 */
@Composable
private fun TimeField(label: String, initial: LocalTime, onSave: (LocalTime) -> Unit) {
    // Eingabe der Uhrzeit
    var text by remember { mutableStateOf(formatClock(initial)) }
    Spacer(Modifier.height(14.dp))
    Field(label, text, { new ->
        text = new
        if (new.substringAfter(':', "").length == 2) parseClock(new)?.let(onSave)
    }, mono = true)
}

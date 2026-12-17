/*
 * Wochenplan laden und anzeigen.
 */
package de.oscar.tagesplan.tagesplan.ui

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.R
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.global.logik.PlanEditing.timeOf
import de.oscar.tagesplan.global.logik.WeekImport
import de.oscar.tagesplan.global.logik.WeekPlan
import de.oscar.tagesplan.global.logik.WeekRules.dayName
import de.oscar.tagesplan.global.ui.ConfirmRow
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.tagesplan.daten.ImportReader.readImport
import de.oscar.tagesplan.tagesplan.logik.ShareImport.MAX_IMPORT_BYTES
import java.time.DayOfWeek

/**
 * Wochenplan als JSON-Datei laden (Format: docs/wochenplan-format.md), Übersicht je Tag, entfernen.
 *
 * @param week Wochenplan
 * @param onImport wird mit dem Dateitext aufgerufen
 * @param onClear wird beim Entfernen aufgerufen
 * @param eveningAsk Schalter zur Abend-Wahl, wenn die Küche aus ist, sonst null
 */
@Composable
internal fun WeekImportSection(week: WeekPlan?, onImport: (String) -> WeekImport, onClear: () -> Unit, eveningAsk: (@Composable () -> Unit)?) {
    val context = LocalContext.current
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // Text, Fehler?
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = readImport(context, uri)
        message = when {
            bytes == null -> "Die Datei ließ sich nicht öffnen." to true
            bytes.size > MAX_IMPORT_BYTES -> "Die Datei ist zu groß (über 1 MB)." to true
            else -> when (val r = onImport(bytes.toString(Charsets.UTF_8))) {
                is WeekImport.Ok -> "Wochenplan geladen: ${r.week.values.sumOf { it.entries.size }} Termine, " +
                    "${r.week.values.count { it.template != null }} Tage mit eigener Vorlage." to false
                is WeekImport.Error -> "Nicht geladen: ${r.message} Der bisherige Plan bleibt." to true
            }
        }
    }
    val template = remember { context.resources.openRawResource(R.raw.wochenplan_vorlage).use { it.readBytes().toString(Charsets.UTF_8) } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(template.toByteArray(Charsets.UTF_8)) } }.isSuccess
        message = if (ok) "Vorlage gespeichert. Anpassen und über „Wochenplan laden“ einlesen." to false else "Vorlage ließ sich nicht speichern." to true
    }
    Text(
        "Termine je Wochentag aus einer JSON-Datei, auf Wunsch mit eigener Tagesvorlage. Sie liegen über dem Tagesplan des Tages; an Tagen ohne Eintrag gilt der normale Tagesplan.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp),
    )
    if (week != null) {
        DayOfWeek.entries.forEach { day ->
            val d = week[day]
            val entries = d?.entries.orEmpty()
            val template = d?.template?.let { "Eigene Vorlage (${it.size} Blöcke)" }
            SettingRow(
                label = dayName(day),
                value = if (entries.isEmpty()) "—" else "${entries.size}",
                valueColor = if (entries.isEmpty()) Ink.Tertiary else Ink.Secondary,
                hint = (listOfNotNull(template) + entries.map { formatClock(timeOf(it.fromMin)) + " " + it.title }).joinToString(" · ").ifBlank { null },
            )
        }
    }
    SettingRow(
        label = if (week == null) "Wochenplan laden" else "Neue Datei laden",
        hint = "JSON-Datei vom Handy wählen. Eine neue Datei ersetzt den bisherigen Wochenplan.",
        value = "WÄHLEN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable { pick.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
    )
    SettingRow(
        label = "Vorlage als Datei",
        hint = "Beispiel-Wochenplan (Termine, Tagesvorlage mit Nap-Wecker) als JSON-Datei speichern, z. B. in Downloads. Format: docs/wochenplan-format.md.",
        value = "SPEICHERN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable { save.launch("kronos-wochenplan.json") },
    )
    SettingRow(
        label = "Vorlage kopieren",
        hint = "Derselbe JSON-Text in die Zwischenablage, z. B. zum Einfügen in einen KI-Chat.",
        value = "KOPIEREN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable {
            context.getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("Kronos Wochenplan", template))
            message = "Vorlage kopiert." to false
        },
    )
    message?.let { (text, error) ->
        Text(text, style = Type.RowHint, color = if (error) BlockColors.Red else BlockColors.Green, modifier = Modifier.padding(vertical = 8.dp))
    }
    // Ohne Küche gibt es deren Optionsseite nicht: der Schalter steht dann hier.
    if (eveningAsk != null) eveningAsk()
    else Text("Die Frage zur Abend-Wahl steht unter Optionen → Küche.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp))
    if (week != null) {
        ConfirmRow(
            label = "Wochenplan entfernen",
            detail = "",
            confirmText = "Termine aller Tage löschen? Nochmal tippen.",
            onConfirm = { onClear(); message = null },
        )
    }
}

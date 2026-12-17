/*
 * Optionen → App → Update.
 */
package de.oscar.tagesplan.einstellungen.ui

import android.content.Context
import android.content.Intent
import android.net.Uri
import android.provider.Settings
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.oscar.tagesplan.einstellungen.daten.AutoUpdate
import de.oscar.tagesplan.einstellungen.daten.GitHubUpdater
import de.oscar.tagesplan.einstellungen.daten.Release
import de.oscar.tagesplan.einstellungen.daten.TokenStore
import de.oscar.tagesplan.einstellungen.daten.UpdateError
import de.oscar.tagesplan.einstellungen.logik.Versions.isNewer
import de.oscar.tagesplan.global.ui.ConfirmRow
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.io.File
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Job
import kotlinx.coroutines.launch

/**
 * Update aus dem privaten GitHub-Repo: Token (verschlüsselt, nur lokal), Suche, Download mit Fortschritt,
 * Installation über den System-Installer. [active]: bei Rückkehr aus den Systemeinstellungen neu prüfen.
 *
 * @param active true, solange der Bildschirm sichtbar ist
 */
@Composable
internal fun UpdateSection(active: Boolean) {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    val tokens = remember { TokenStore(context) }
    val installed = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty() }
    // true = ein GitHub-Token ist gespeichert
    var hasToken by remember { mutableStateOf(tokens.load() != null) }
    // Schalter automatische Update-Suche
    var autoCheck by remember { mutableStateOf(tokens.autoCheck) }
    // Hat die automatische Suche beim Start etwas gefunden, steht es hier gleich zum Herunterladen bereit.
    var state by remember { mutableStateOf<UpdateUi>(AutoUpdate.found?.let { UpdateUi.Available(it) } ?: UpdateUi.Idle) }
    // Laufender Download, zum Abbrechen
    var job by remember { mutableStateOf<Job?>(null) }
    val canInstall = remember(active, state) { context.packageManager.canRequestPackageInstalls() }

    // Reste früherer Downloads beim Öffnen wegräumen (es läuft hier noch keiner).
    LaunchedEffect(Unit) { GitHubUpdater.clean(updatesDir(context)) }

    /**
     * Zeigt zu einem Fehler die passende Meldung.
     *
     * @param e aufgetretener Fehler
     */
    fun fail(e: Throwable) {
        state = when (e) {
            is CancellationException -> UpdateUi.Failed("Download abgebrochen.")
            is UpdateError -> UpdateUi.Failed(e.message.orEmpty())
            else -> UpdateUi.Failed("Unerwarteter Fehler. Bitte erneut versuchen.")
        }
    }

    /** Sucht nach einem neuen Release. */
    fun check() {
        val token = tokens.load() ?: run {
            state = UpdateUi.Failed("Erst einen Token eintragen.")
            return
        }
        state = UpdateUi.Checking
        job = scope.launch {
            try {
                val release = GitHubUpdater.latest(token)
                state = if (isNewer(release.tag, installed)) UpdateUi.Available(release) else UpdateUi.UpToDate(release.tag)
                if (state is UpdateUi.UpToDate) GitHubUpdater.clean(updatesDir(context))
            } catch (e: Throwable) {
                if (e is CancellationException) throw e
                fail(e)
            }
        }
    }

    /**
     * Übergibt die APK an den Installer des Systems.
     *
     * @param file Datei
     */
    fun install(file: File) {
        val uri = FileProvider.getUriForFile(context, "${context.packageName}.updates", file)
        context.startActivity(
            Intent(Intent.ACTION_VIEW)
                .setDataAndType(uri, "application/vnd.android.package-archive")
                .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION or Intent.FLAG_ACTIVITY_NEW_TASK),
        )
    }

    /**
     * Lädt die APK mit Fortschritt herunter.
     *
     * @param release Release von GitHub
     */
    fun download(release: Release) {
        val token = tokens.load() ?: run {
            state = UpdateUi.Failed("Erst einen Token eintragen.")
            return
        }
        state = UpdateUi.Downloading(release, 0f)
        job = scope.launch {
            try {
                val file = GitHubUpdater.download(release, token, updatesDir(context)) { p -> state = UpdateUi.Downloading(release, p) }
                state = UpdateUi.Ready(release, file)
                if (context.packageManager.canRequestPackageInstalls()) install(file)
            } catch (e: Throwable) {
                fail(e)
            }
        }
    }

    SettingRow(label = "Installiert", value = installed, valueColor = Ink.Secondary)
    TokenRows(hasToken, onSave = { tokens.save(it); hasToken = true }, onClear = { tokens.clear(); hasToken = false })
    SettingRow(
        label = "Automatisch nach Updates suchen",
        hint = "Einmal beim Öffnen der App.",
        value = if (autoCheck) "AN" else "AUS",
        valueColor = if (autoCheck) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(autoCheck, role = Role.Switch) { autoCheck = it; tokens.autoCheck = it },
    )
    if (autoCheck) AutoUpdate.note?.let { Status(it, Ink.Tertiary) }

    when (val s = state) {
        UpdateUi.Idle -> Unit
        UpdateUi.Checking -> Status("Suche …", Ink.Secondary)
        is UpdateUi.UpToDate -> Status("Aktuell. Neuestes Release: ${s.tag}", BlockColors.Green)
        is UpdateUi.Failed -> Status(s.message, BlockColors.Red)
        is UpdateUi.Available -> ReleaseInfo(s.release)
        is UpdateUi.Downloading -> {
            ReleaseInfo(s.release)
            Progress(s.progress)
        }
        is UpdateUi.Ready -> {
            ReleaseInfo(s.release)
            if (!canInstall) {
                SettingRow(
                    label = "Installation erlauben",
                    hint = "Einmalig „Aus dieser Quelle installieren“ für Kronos einschalten, dann zurückkehren.",
                    value = "ÖFFNEN",
                    valueColor = BlockColors.Red,
                    modifier = Modifier.clickable {
                        context.startActivity(Intent(Settings.ACTION_MANAGE_UNKNOWN_APP_SOURCES, Uri.parse("package:${context.packageName}")))
                    },
                )
            }
        }
    }

    Row(verticalAlignment = Alignment.CenterVertically) {
        when (val s = state) {
            is UpdateUi.Available -> TextAction("Herunterladen und installieren", BlockColors.Green) { download(s.release) }
            is UpdateUi.Downloading -> TextAction("Abbrechen", Ink.Secondary) { job?.cancel() }
            is UpdateUi.Ready -> TextAction("Installieren", if (canInstall) BlockColors.Green else Ink.Tertiary) {
                if (canInstall) install(s.file)
            }
            UpdateUi.Checking -> Unit
            else -> TextAction("Nach Update suchen", if (hasToken) Ink.Primary else Ink.Tertiary) { check() }
        }
    }
}

/** Ablauf der Update-Suche, nur auf Knopfdruck. */
private sealed interface UpdateUi {
    /** Noch nichts gesucht. */
    data object Idle : UpdateUi
    /** Suche läuft. */
    data object Checking : UpdateUi
    /**
     * Die installierte Version ist aktuell.
     *
     * @property tag Release-Tag
     */
    data class UpToDate(val tag: String) : UpdateUi
    /**
     * Ein neueres Release liegt vor.
     *
     * @property release Release von GitHub
     */
    data class Available(val release: Release) : UpdateUi
    /**
     * Download läuft.
     *
     * @property release Release von GitHub
     * @property progress Fortschritt (0 bis 1)
     */
    data class Downloading(val release: Release, val progress: Float) : UpdateUi
    /**
     * APK ist geladen und kann installiert werden.
     *
     * @property release Release von GitHub
     * @property file Datei
     */
    data class Ready(val release: Release, val file: File) : UpdateUi
    /**
     * Fehler mit Meldung.
     *
     * @property message Meldungstext
     */
    data class Failed(val message: String) : UpdateUi
}

/**
 * Ordner für geladene APKs.
 *
 * @param context Android-Context
 * @return Ordner im Cache
 */
private fun updatesDir(context: Context) = File(context.cacheDir, "updates")

/**
 * Token: gespeichert (nie im Klartext) mit Löschen, sonst Eingabe mit Kurzanleitung.
 *
 * @param hasToken true = ein Token ist gespeichert
 * @param onSave wird mit dem Ergebnis beim Speichern aufgerufen
 * @param onClear wird beim Entfernen aufgerufen
 */
@Composable
private fun TokenRows(hasToken: Boolean, onSave: (String) -> Unit, onClear: () -> Unit) {
    if (hasToken) {
        ConfirmRow(label = "Token gespeichert", detail = "LÖSCHEN", confirmText = "Token wirklich löschen? Nochmal tippen.", onConfirm = onClear)
        return
    }
    // Token-Eingabe, wird nur bis zum Speichern gehalten
    var input by remember { mutableStateOf("") }
    Column(Modifier.padding(vertical = 14.dp)) {
        Text("GitHub-Token", style = Type.RowTitle, color = Ink.Primary)
        Text(
            "Auf github.com unter Settings → Developer settings → Fine-grained tokens einen Token nur für das Repo Kronos " +
                "mit „Contents: Read-only“ erstellen. Hier einfügen; er bleibt verschlüsselt auf diesem Handy.",
            style = Type.RowHint,
            color = Ink.Tertiary,
        )
        Spacer(Modifier.height(12.dp))
        BasicTextField(
            value = input,
            onValueChange = { input = it.trim() },
            singleLine = true,
            textStyle = Type.Clock.copy(color = Ink.Primary),
            cursorBrush = SolidColor(Ink.Primary),
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password, autoCorrectEnabled = false),
            modifier = Modifier.fillMaxWidth().padding(vertical = 6.dp),
        )
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Track))
        TextAction("Token speichern", if (input.length >= 20) Ink.Primary else Ink.Tertiary) {
            if (input.length >= 20) onSave(input)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

/**
 * Statuszeile mit farbiger Marke.
 *
 * @param text Text
 * @param color Farbe
 */
@Composable
private fun Status(text: String, color: androidx.compose.ui.graphics.Color) {
    Row(Modifier.fillMaxWidth().padding(top = 14.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.width(6.dp).height(6.dp).background(color))
        Spacer(Modifier.width(10.dp))
        Text(text, style = Type.RowHint, color = color)
    }
}

/**
 * Neue Version: Tag groß in Mono, darunter die Release-Hinweise (gekürzt).
 *
 * @param release Release von GitHub
 */
@Composable
private fun ReleaseInfo(release: Release) {
    Column(Modifier.padding(top = 16.dp)) {
        Label("Neu verfügbar", color = BlockColors.Green)
        Spacer(Modifier.height(6.dp))
        Text(release.tag, style = Type.Countdown.copy(fontSize = Type.NextTitle.fontSize), color = Ink.Primary)
        if (release.notes.isNotBlank()) {
            Spacer(Modifier.height(6.dp))
            Text(release.notes, style = Type.RowHint, color = Ink.Secondary, maxLines = 6, overflow = TextOverflow.Ellipsis)
        }
    }
}

/**
 * Dünne Leiste mit Prozent in Mono.
 *
 * @param progress Fortschritt (0 bis 1)
 */
@Composable
private fun Progress(progress: Float) {
    Row(Modifier.fillMaxWidth().padding(top = 16.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.weight(1f).height(2.dp).background(Ink.Track)) {
            Box(Modifier.fillMaxWidth(progress.coerceIn(0f, 1f)).height(2.dp).background(BlockColors.Green))
        }
        Spacer(Modifier.width(12.dp))
        Text("${(progress * 100).toInt()} %", style = Type.Clock, color = Ink.Secondary)
    }
}

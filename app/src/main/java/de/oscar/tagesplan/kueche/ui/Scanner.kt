/*
 * Foto aufnehmen und lesen lassen.
 */
package de.oscar.tagesplan.kueche.ui

import android.Manifest
import android.content.Context
import android.content.pm.PackageManager
import android.graphics.Bitmap
import android.net.Uri
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.core.content.FileProvider
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.TextReader
import de.oscar.tagesplan.kueche.logik.NutritionLabel.parseNutritionText
import de.oscar.tagesplan.kueche.logik.ScanResult
import java.io.File
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/** Meldung, wenn auf dem Foto keine Nährwerte stehen */
private const val NO_NUTRITION = "Nichts Lesbares gefunden. Näher, gerade und gut beleuchtet?"

/**
 * Foto machen oder aus der Galerie wählen, lokal lesen, das Ergebnis als Vorschlag liefern. Das Foto wird nie
 * gespeichert. [capturing] = die eigene Aufnahme-Ansicht ist offen ([ScanOverlay] zeigt sie).
 *
 * @param busy true = liest gerade
 * @param message Meldungstext
 * @param capturing true = Kamera-Ansicht offen
 * @param camera startet die Kamera
 * @param gallery öffnet die Galerie
 * @param shot verarbeitet eine Aufnahme
 * @param cancel bricht die Aufnahme ab
 */
class Scanner internal constructor(
    /** true = Text wird gelesen */
    val busy: Boolean,
    /** Ergebnis oder Fehler */
    val message: String?,
    /** true = eigene Kamera offen */
    val capturing: Boolean,
    val camera: () -> Unit,
    val gallery: () -> Unit,
    internal val shot: (Bitmap) -> Unit,
    internal val cancel: () -> Unit,
)

/**
 * Prüft die Kamera-Erlaubnis.
 *
 * @param context Android-Context
 * @return true, wenn erteilt
 */
fun hasCameraPermission(context: Context) = ContextCompat.checkSelfPermission(context, Manifest.permission.CAMERA) == PackageManager.PERMISSION_GRANTED

/**
 * [inApp] = mit der Kamera-Erlaubnis nimmt die eigene Aufnahme-Ansicht auf (auch über dem Sperrbildschirm, ohne
 * Entsperren); sonst oder ohne Erlaubnis die System-Kamera. [parse] macht aus dem erkannten Text das Ergebnis (null = nichts).
 *
 * @param inApp true = eigene Aufnahme-Ansicht verwenden
 * @param nothing Meldung, wenn nichts erkannt wurde
 * @param parse wertet den erkannten Text aus
 * @param requirePermission true = ohne Kamera-Erlaubnis nur ein Hinweis
 * @param receipt true = Kassenbon (andere Bildaufbereitung)
 * @param onResult wird mit dem Ergebnis aufgerufen
 * @return Scanner
 */
@Composable
fun <T> rememberTextScanner(inApp: Boolean, nothing: String, parse: (String) -> T?, requirePermission: Boolean = false, receipt: Boolean = false, onResult: (T) -> Unit): Scanner {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    // true = Text wird gelesen
    var busy by remember { mutableStateOf(false) }
    // true = eigene Kamera offen
    var capturing by remember { mutableStateOf(false) }
    // Ergebnis oder Fehler
    var message by remember { mutableStateOf<String?>(null) }
    val parser by rememberUpdatedState(parse)
    val receiver by rememberUpdatedState(onResult)
    // Zwischenablage nur im App-Cache (derselbe freigegebene Ordner wie beim Update), nie in der Galerie.
    val file = remember { File(context.cacheDir, "updates/scan.jpg") }
    val photo = remember { FileProvider.getUriForFile(context, context.packageName + ".updates", file) }

    /**
     * Wertet den erkannten Text aus.
     *
     * @param text Text, null = keiner
     */
    fun handle(text: String?) {
        busy = false
        val result = text?.let { parser(it) }
        when {
            text == null -> message = "Texterkennung nicht möglich."
            result == null -> message = nothing
            else -> receiver(result)
        }
    }

    /**
     * Liest ein Bild aus der Galerie.
     *
     * @param uri Adresse der Datei
     */
    fun read(uri: Uri) {
        busy = true
        message = null
        scope.launch {
            val text = withContext(Dispatchers.Default) { TextReader.read(context, uri, receipt) }
            file.delete()
            handle(text)
        }
    }

    /**
     * Liest eine eigene Aufnahme.
     *
     * @param bitmap Aufnahme im Speicher
     */
    fun read(bitmap: Bitmap) {
        capturing = false
        busy = true
        message = null
        scope.launch { handle(withContext(Dispatchers.Default) { TextReader.read(context, bitmap, receipt) }) }
    }
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) read(photo) else file.delete() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(::read) }
    return Scanner(
        busy, message, capturing,
        camera = {
            if (requirePermission && !hasCameraPermission(context)) message = "Kamera-Erlaubnis fehlt: Optionen → Küche → Kamera für Fotos."
            else if (inApp && hasCameraPermission(context)) capturing = true
            else { file.parentFile?.mkdirs(); shoot.launch(photo) }
        },
        gallery = { pick.launch("image/*") },
        shot = { read(it) },
        cancel = { capturing = false },
    )
}

/**
 * Nährwerttabelle fotografieren.
 *
 * @param inApp true = eigene Aufnahme-Ansicht verwenden
 * @param onResult wird mit dem Ergebnis aufgerufen
 * @return Scanner
 */
@Composable
fun rememberScanner(inApp: Boolean = false, onResult: (ScanResult) -> Unit): Scanner =
    rememberTextScanner(inApp, NO_NUTRITION, { parseNutritionText(it).takeIf { r -> !r.isEmpty } }, onResult = onResult)

/**
 * Die eigene Aufnahme-Ansicht über dem Inhalt, solange [Scanner.capturing].
 *
 * @param scanner Foto- und Texterkennung
 */
@Composable
fun ScanOverlay(scanner: Scanner) {
    if (scanner.capturing) CameraCapture(scanner.shot, scanner.cancel)
}

/**
 * Die zwei Knöpfe samt Hinweis; [what] sagt, was fotografiert wird.
 *
 * @param scanner Foto- und Texterkennung
 * @param what was fotografiert werden soll
 */
@Composable
fun ScanActions(scanner: Scanner, what: String) {
    Row {
        TextAction(if (scanner.busy) "Liest …" else "Foto: $what", BlockColors.Green) { if (!scanner.busy) scanner.camera() }
        Spacer(Modifier.width(24.dp))
        TextAction("Galerie", Ink.Secondary) { if (!scanner.busy) scanner.gallery() }
    }
    scanner.message?.let { Text(it, style = Type.RowHint, color = BlockColors.Red) }
}

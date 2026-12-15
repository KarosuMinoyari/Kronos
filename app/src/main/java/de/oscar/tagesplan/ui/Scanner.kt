package de.oscar.tagesplan.ui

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
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import androidx.core.content.FileProvider
import de.oscar.tagesplan.logic.ScanResult
import de.oscar.tagesplan.logic.parseNutritionText
import de.oscar.tagesplan.scan.TextReader
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

/** Foto machen oder aus der Galerie wählen, lokal lesen, Zahlen als Vorschlag liefern. Das Foto wird danach gelöscht. */
class Scanner internal constructor(val busy: Boolean, val message: String?, val camera: () -> Unit, val gallery: () -> Unit)

@Composable
fun rememberScanner(onResult: (ScanResult) -> Unit): Scanner {
    val context = LocalContext.current
    val scope = rememberCoroutineScope()
    var busy by remember { mutableStateOf(false) }
    var message by remember { mutableStateOf<String?>(null) }
    // Zwischenablage nur im App-Cache (derselbe freigegebene Ordner wie beim Update), nie in der Galerie.
    val file = remember { File(context.cacheDir, "updates/scan.jpg") }
    val photo = remember { FileProvider.getUriForFile(context, context.packageName + ".updates", file) }

    fun read(uri: Uri) {
        busy = true
        message = null
        scope.launch {
            val text = withContext(Dispatchers.Default) { TextReader.read(context, uri) }
            file.delete()
            busy = false
            val result = text?.let(::parseNutritionText)
            when {
                text == null -> message = "Texterkennung nicht möglich."
                result == null || result.isEmpty -> message = "Nichts Lesbares gefunden. Näher, gerade und gut beleuchtet?"
                else -> onResult(result)
            }
        }
    }
    val shoot = rememberLauncherForActivityResult(ActivityResultContracts.TakePicture()) { ok -> if (ok) read(photo) else file.delete() }
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.GetContent()) { uri -> uri?.let(::read) }
    return Scanner(
        busy, message,
        camera = { file.parentFile?.mkdirs(); shoot.launch(photo) },
        gallery = { pick.launch("image/*") },
    )
}

/** Die zwei Knöpfe samt Hinweis; [what] sagt, was fotografiert wird. */
@Composable
fun ScanActions(scanner: Scanner, what: String) {
    Row {
        TextAction(if (scanner.busy) "Liest …" else "Foto: $what", BlockColors.Green) { if (!scanner.busy) scanner.camera() }
        Spacer(Modifier.width(24.dp))
        TextAction("Galerie", Ink.Secondary) { if (!scanner.busy) scanner.gallery() }
    }
    scanner.message?.let { Text(it, style = Type.RowHint, color = BlockColors.Red) }
}

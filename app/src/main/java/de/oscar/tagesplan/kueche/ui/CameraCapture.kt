/*
 * Eigene Kamera-Ansicht (CameraX).
 */
package de.oscar.tagesplan.kueche.ui

import android.content.Context
import android.content.ContextWrapper
import android.graphics.Bitmap
import android.graphics.Matrix
import androidx.activity.compose.BackHandler
import androidx.camera.core.CameraSelector
import androidx.camera.core.ImageCapture
import androidx.camera.core.ImageCaptureException
import androidx.camera.core.ImageProxy
import androidx.camera.core.Preview
import androidx.camera.lifecycle.ProcessCameraProvider
import androidx.camera.view.PreviewView
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.viewinterop.AndroidView
import androidx.core.content.ContextCompat
import androidx.lifecycle.LifecycleOwner
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type

/**
 * Sucht den Lebenszyklus-Besitzer eines Context.
 *
 * @return Besitzer oder null
 */
internal tailrec fun Context.lifecycleOwner(): LifecycleOwner? = when (this) {
    is LifecycleOwner -> this
    is ContextWrapper -> baseContext.lifecycleOwner()
    else -> null
}

/**
 * Eigene Aufnahme-Ansicht (CameraX) über dem Sperrbildschirm: Vorschau, Auslöser. Die Aufnahme wird nur im Speicher
 * gelesen ([onShot]), nichts wird gespeichert. Braucht die Kamera-Erlaubnis (Optionen → Küche).
 *
 * @param onShot wird mit der Aufnahme aufgerufen
 * @param onCancel wird beim Abbrechen aufgerufen
 */
@Composable
internal fun CameraCapture(onShot: (Bitmap) -> Unit, onCancel: () -> Unit) {
    val context = LocalContext.current
    val owner = remember { context.lifecycleOwner() }
    val previewView = remember { PreviewView(context) }
    val capture = remember { ImageCapture.Builder().setCaptureMode(ImageCapture.CAPTURE_MODE_MINIMIZE_LATENCY).build() }
    // Meldung, wenn Kamera oder Aufnahme scheitert
    var error by remember { mutableStateOf<String?>(null) }
    // true = Aufnahme läuft, Knopf gesperrt
    var shooting by remember { mutableStateOf(false) }
    BackHandler(onBack = onCancel)

    DisposableEffect(owner) {
        val future = ProcessCameraProvider.getInstance(context)
        future.addListener({
            runCatching {
                val provider = future.get()
                val preview = Preview.Builder().build().also { it.surfaceProvider = previewView.surfaceProvider }
                provider.unbindAll()
                provider.bindToLifecycle(owner ?: error("kein Lifecycle"), CameraSelector.DEFAULT_BACK_CAMERA, preview, capture)
            }.onFailure { error = "Kamera nicht verfügbar." }
        }, ContextCompat.getMainExecutor(context))
        onDispose { runCatching { future.get().unbindAll() } }
    }

    Box(Modifier.fillMaxSize().background(Ink.Background)) {
        AndroidView({ previewView }, Modifier.fillMaxSize())
        Column(Modifier.fillMaxSize().safeDrawingPadding().padding(20.dp)) {
            Row(Modifier.fillMaxWidth()) {
                Box(Modifier.background(Ink.Background.copy(alpha = 0.6f))) { TextAction("Abbrechen", Ink.Primary, onCancel) }
            }
            Box(Modifier.weight(1f))
            error?.let { Text(it, style = Type.RowHint, color = BlockColors.Red) }
            Box(Modifier.fillMaxWidth(), contentAlignment = Alignment.Center) {
                Box(
                    Modifier.size(72.dp).background(Ink.Primary, CircleShape)
                        .clickable(enabled = !shooting) {
                            shooting = true
                            capture.takePicture(
                                ContextCompat.getMainExecutor(context),
                                /** Empfängt das Ergebnis der Aufnahme. */
                                object : ImageCapture.OnImageCapturedCallback() {
                                    /**
                                     * Übergibt das gedrehte Bild.
                                     *
                                     * @param image aufgenommenes Bild
                                     */
                                    override fun onCaptureSuccess(image: ImageProxy) {
                                        val bitmap = runCatching { image.toBitmap().rotated(image.imageInfo.rotationDegrees) }.getOrNull()
                                        image.close()
                                        if (bitmap != null) onShot(bitmap) else { error = "Aufnahme nicht lesbar."; shooting = false }
                                    }

                                    /**
                                     * Zeigt eine Meldung, wenn die Aufnahme scheitert.
                                     *
                                     * @param exception aufgetretener Fehler
                                     */
                                    override fun onError(exception: ImageCaptureException) {
                                        error = "Aufnahme fehlgeschlagen."
                                        shooting = false
                                    }
                                },
                            )
                        }
                        .semantics { contentDescription = "Aufnehmen" },
                )
            }
            Box(Modifier.height(8.dp))
        }
    }
}

/**
 * Dreht ein Bild.
 *
 * @param degrees Drehwinkel
 * @return gedrehtes Bild
 */
private fun Bitmap.rotated(degrees: Int): Bitmap = if (degrees == 0) this else Bitmap.createBitmap(this, 0, 0, width, height, Matrix().apply { postRotate(degrees.toFloat()) }, true).also { recycle() }

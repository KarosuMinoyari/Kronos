package de.oscar.tagesplan.scan

import android.content.Context
import android.graphics.Bitmap
import android.graphics.ImageDecoder
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import de.oscar.tagesplan.logic.SCAN_MAX_PX
import java.io.File
import kotlin.math.max

/**
 * Lokale Texterkennung (Tesseract, deutsches Sprachmodell aus den App-Dateien). Kein Netz, das Foto wird nur im Speicher
 * gelesen und danach verworfen. Läuft nur auf Knopfdruck und gehört in einen Hintergrund-Thread.
 */
object TextReader {
    private const val MODEL = "deu.traineddata"

    private fun dataDir(context: Context) = File(context.filesDir, "tesseract")

    /** Sprachmodell einmalig aus den Assets in den Ordner kopieren, den Tesseract lesen kann. */
    private fun ensureModel(context: Context): Boolean = runCatching {
        val target = File(dataDir(context), "tessdata/$MODEL")
        // Nicht openFd: die Datei ist im APK komprimiert, openFd wirft dann (Ursache von „Texterkennung nicht möglich“ bis 1.43.1).
        if (!target.exists() || target.length() == 0L) {
            target.parentFile!!.mkdirs()
            val part = File(target.path + ".part")
            context.assets.open("tessdata/$MODEL").use { input -> part.outputStream().use { input.copyTo(it) } }
            if (!part.renameTo(target)) return@runCatching false
        }
        true
    }.getOrDefault(false)

    /** Foto lesen (EXIF-Drehung wird beachtet), höchstens [SCAN_MAX_PX] lang. */
    private fun decode(context: Context, uri: Uri): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // Tesseract braucht Pixel im Arbeitsspeicher
            val longest = max(info.size.width, info.size.height)
            if (longest > SCAN_MAX_PX) decoder.setTargetSize(info.size.width * SCAN_MAX_PX / longest, info.size.height * SCAN_MAX_PX / longest)
        }
    }.getOrNull()

    /** Erkannter Text oder null, wenn das Foto oder das Modell nicht lesbar war. */
    fun read(context: Context, uri: Uri): String? {
        if (!ensureModel(context)) return null
        val bitmap = decode(context, uri) ?: return null
        return recognize(context, bitmap)
    }

    /** Aufnahme aus der eigenen Kamera (nur im Speicher), höchstens [SCAN_MAX_PX] lang; das Bitmap wird danach freigegeben. */
    fun read(context: Context, photo: Bitmap): String? {
        if (!ensureModel(context)) return null
        val longest = max(photo.width, photo.height)
        val bitmap = if (longest > SCAN_MAX_PX) Bitmap.createScaledBitmap(photo, photo.width * SCAN_MAX_PX / longest, photo.height * SCAN_MAX_PX / longest, true) else photo
        if (bitmap !== photo) photo.recycle()
        return recognize(context, bitmap)
    }

    private fun recognize(context: Context, bitmap: Bitmap): String? {
        val tess = TessBaseAPI()
        return try {
            if (tess.init(dataDir(context).absolutePath, "deu")) { tess.setImage(bitmap); tess.getUTF8Text() } else null
        } finally {
            tess.recycle()
            bitmap.recycle()
        }
    }
}

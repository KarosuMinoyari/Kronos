/*
 * Lokale Texterkennung mit Tesseract.
 */
package de.oscar.tagesplan.kueche.daten

import android.content.Context
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.ColorMatrix
import android.graphics.ColorMatrixColorFilter
import android.graphics.ImageDecoder
import android.graphics.Paint
import android.net.Uri
import com.googlecode.tesseract.android.TessBaseAPI
import de.oscar.tagesplan.kueche.logik.NutritionLabel.SCAN_MAX_PX
import java.io.File
import kotlin.math.max

/** Kassenbons sind lang und schmal: mehr Pixel, damit die kleine Schrift lesbar bleibt. */
const val RECEIPT_MAX_PX = 3200

/**
 * Lokale Texterkennung (Tesseract, deutsches Sprachmodell aus den App-Dateien). Kein Netz, das Foto wird nur im Speicher
 * gelesen und danach verworfen. Läuft nur auf Knopfdruck und gehört in einen Hintergrund-Thread. [receipt] = Kassenbon:
 * größer, Graustufen mit kräftigem Kontrast und eine einzelne Textspalte.
 */
object TextReader {
    /** Deutsches Tesseract-Modell in den Assets */
    private const val MODEL = "deu.traineddata"

    /**
     * Ordner des Sprachmodells.
     *
     * @param context Android-Context
     * @return Ordner
     */
    private fun dataDir(context: Context) = File(context.filesDir, "tesseract")

    /**
     * Sprachmodell einmalig aus den Assets in den Ordner kopieren, den Tesseract lesen kann.
     *
     * @param context Android-Context
     * @return true, wenn das Modell bereit ist
     */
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

    /**
     * Foto lesen (EXIF-Drehung wird beachtet), höchstens [limit] lang.
     *
     * @param context Android-Context
     * @param uri Adresse der Datei
     * @param limit größte Kantenlänge in px
     * @return Bild oder null
     */
    private fun decode(context: Context, uri: Uri, limit: Int): Bitmap? = runCatching {
        ImageDecoder.decodeBitmap(ImageDecoder.createSource(context.contentResolver, uri)) { decoder, info, _ ->
            decoder.allocator = ImageDecoder.ALLOCATOR_SOFTWARE // Tesseract braucht Pixel im Arbeitsspeicher
            val longest = max(info.size.width, info.size.height)
            if (longest > limit) decoder.setTargetSize(info.size.width * limit / longest, info.size.height * limit / longest)
        }
    }.getOrNull()

    /**
     * Erkannter Text oder null, wenn das Foto oder das Modell nicht lesbar war.
     *
     * @param context Android-Context
     * @param uri Adresse der Datei
     * @param receipt true = Kassenbon (andere Bildaufbereitung)
     * @return Text oder null
     */
    fun read(context: Context, uri: Uri, receipt: Boolean = false): String? {
        if (!ensureModel(context)) return null
        val bitmap = decode(context, uri, if (receipt) RECEIPT_MAX_PX else SCAN_MAX_PX) ?: return null
        return recognize(context, bitmap, receipt)
    }

    /**
     * Aufnahme aus der eigenen Kamera (nur im Speicher); das Bitmap wird danach freigegeben.
     *
     * @param context Android-Context
     * @param photo Aufnahme
     * @param receipt true = Kassenbon (andere Bildaufbereitung)
     * @return Text oder null
     */
    fun read(context: Context, photo: Bitmap, receipt: Boolean = false): String? {
        if (!ensureModel(context)) return null
        val limit = if (receipt) RECEIPT_MAX_PX else SCAN_MAX_PX
        val longest = max(photo.width, photo.height)
        val bitmap = if (longest > limit) Bitmap.createScaledBitmap(photo, photo.width * limit / longest, photo.height * limit / longest, true) else photo
        if (bitmap !== photo) photo.recycle()
        return recognize(context, bitmap, receipt)
    }

    /**
     * Graustufen mit Kontrast: Thermopapier ist blass, so hebt sich die Schrift ab.
     *
     * @param src Ausgangsbild
     * @return aufbereitetes Bild
     */
    private fun contrasted(src: Bitmap): Bitmap {
        val out = Bitmap.createBitmap(src.width, src.height, Bitmap.Config.ARGB_8888)
        val m = ColorMatrix().apply { setSaturation(0f) }
        val k = 1.7f
        m.postConcat(ColorMatrix(floatArrayOf(k, 0f, 0f, 0f, -127.5f * k + 127.5f, 0f, k, 0f, 0f, -127.5f * k + 127.5f, 0f, 0f, k, 0f, -127.5f * k + 127.5f, 0f, 0f, 0f, 1f, 0f)))
        Canvas(out).drawBitmap(src, 0f, 0f, Paint().apply { colorFilter = ColorMatrixColorFilter(m) })
        src.recycle()
        return out
    }

    /**
     * Zeilen mit einem Preis am Ende; Maß dafür, wie gut ein Bon gelesen wurde.
     *
     * @param text erkannter Text
     * @return Anzahl Zeilen mit Preis
     */
    private fun priceLines(text: String): Int = text.lines().count { Regex("\\d[.,]\\s?\\d{2}\\s*\\S?\\s*$").containsMatchIn(it) }

    /**
     * Führt die Texterkennung aus.
     *
     * @param context Android-Context
     * @param input aktuelle Eingabe
     * @param receipt true = Kassenbon (andere Bildaufbereitung)
     * @return Text oder null
     */
    private fun recognize(context: Context, input: Bitmap, receipt: Boolean): String? {
        val bitmap = if (receipt) runCatching { contrasted(input) }.getOrDefault(input) else input
        val tess = TessBaseAPI()
        return try {
            if (tess.init(dataDir(context).absolutePath, "deu")) {
                tess.setVariable("user_defined_dpi", "300")
                tess.setImage(bitmap)
                if (receipt) {
                    // Zwei Durchgänge: „eine Spalte“ und automatisch; es gilt der mit mehr Preiszeilen.
                    tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_SINGLE_COLUMN
                    val column = tess.getUTF8Text().orEmpty()
                    if (priceLines(column) >= 4) column else {
                        tess.pageSegMode = TessBaseAPI.PageSegMode.PSM_AUTO
                        val auto = tess.getUTF8Text().orEmpty()
                        if (priceLines(auto) > priceLines(column)) auto else column
                    }
                } else tess.getUTF8Text()
            } else null
        } finally {
            tess.recycle()
            bitmap.recycle()
        }
    }
}

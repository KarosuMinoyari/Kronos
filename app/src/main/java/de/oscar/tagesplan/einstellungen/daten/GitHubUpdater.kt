/*
 * Holt Releases und APK von GitHub.
 */
package de.oscar.tagesplan.einstellungen.daten

import de.oscar.tagesplan.einstellungen.logik.Versions.apkAssetName
import java.io.File
import java.io.IOException
import java.net.HttpURLConnection
import java.net.URL
import kotlin.coroutines.coroutineContext
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.withContext
import org.json.JSONException
import org.json.JSONObject

/**
 * Neuestes Release: Tag, Hinweise und die passende APK (null, wenn keine dabei ist).
 *
 * @property tag Release-Tag
 * @property notes Release-Hinweise
 * @property assetName Dateiname der APK
 * @property assetUrl Adresse der APK
 * @property size Dateigröße in Byte
 */
data class Release(val tag: String, val notes: String, val assetName: String?, val assetUrl: String?, val size: Long)

/**
 * Fehler mit kurzer Meldung für die Oberfläche.
 *
 * @param message Meldungstext
 */
class UpdateError(message: String) : Exception(message)

/**
 * Abruf bei GitHub, nur auf Knopfdruck. Einziger Netzzugriff der App.
 * Der Token geht nur als Authorization-Header an api.github.com, nie an die Download-Weiterleitung, nie in Logs.
 */
object GitHubUpdater {
    private const val LATEST = "https://api.github.com/repos/KarosuMinoyari/Kronos/releases/latest"

    /**
     * Fragt das neueste Release ab.
     *
     * @param token GitHub-Token
     * @return das Release; wirft [UpdateError] bei Fehlern
     */
    suspend fun latest(token: String): Release = withContext(Dispatchers.IO) {
        val c = open(LATEST, token, "application/vnd.github+json")
        try {
            if (c.responseCode != 200) throw httpError(c.responseCode)
            parse(c.inputStream.bufferedReader().use { it.readText() })
        } catch (e: IOException) {
            throw offline()
        } finally {
            c.disconnect()
        }
    }

    /**
     * Lädt die APK nach [dir] (vorher wird der Ordner geleert: alte Downloads weg). [onProgress] 0..1.
     * Abbruch (Coroutine) oder Fehler löschen die halbe Datei.
     *
     * @param release Release von GitHub
     * @param token GitHub-Token
     * @param dir Zielordner
     * @param onProgress wird mit dem Fortschritt aufgerufen
     * @return die heruntergeladene Datei
     */
    suspend fun download(release: Release, token: String, dir: File, onProgress: (Float) -> Unit): File = withContext(Dispatchers.IO) {
        val name = release.assetName ?: throw UpdateError("Im Release fehlt die APK (${apkAssetName(release.tag)}).")
        val url = release.assetUrl ?: throw UpdateError("Im Release fehlt die APK ($name).")
        clean(dir)
        dir.mkdirs()
        val part = File(dir, "$name.part")
        val target = File(dir, name)
        var c = open(url, token, "application/octet-stream")
        try {
            // GitHub leitet auf eine signierte Speicher-Adresse um; dorthin ohne Token.
            if (c.responseCode in 301..308) {
                val location = c.getHeaderField("Location") ?: throw UpdateError("GitHub hat keine Download-Adresse geliefert.")
                c.disconnect()
                c = (URL(location).openConnection() as HttpURLConnection).apply { timeouts() }
            }
            if (c.responseCode != 200) throw httpError(c.responseCode)
            val total = c.contentLengthLong.takeIf { it > 0 } ?: release.size
            var done = 0L
            var shown = -1
            c.inputStream.use { input ->
                part.outputStream().use { out ->
                    val buf = ByteArray(64 * 1024)
                    while (true) {
                        coroutineContext.ensureActive()
                        val n = input.read(buf)
                        if (n < 0) break
                        out.write(buf, 0, n)
                        done += n
                        val percent = if (total > 0) (done * 100 / total).toInt() else 0
                        if (percent != shown) {
                            shown = percent
                            onProgress(percent / 100f)
                        }
                    }
                }
            }
            if (total > 0 && done != total) throw UpdateError("Download unvollständig. Bitte erneut versuchen.")
            if (!part.renameTo(target)) throw UpdateError("Die APK konnte nicht gespeichert werden.")
            target
        } catch (e: IOException) {
            part.delete()
            throw UpdateError("Download abgebrochen. Verbindung prüfen und erneut versuchen.")
        } catch (e: Throwable) {
            part.delete()
            throw e
        } finally {
            c.disconnect()
        }
    }

    /**
     * Alte heruntergeladene APKs entfernen.
     *
     * @param dir Zielordner
     */
    fun clean(dir: File) {
        dir.listFiles()?.forEach { it.delete() }
    }

    /**
     * Öffnet eine Verbindung mit Token.
     *
     * @param url Adresse
     * @param token GitHub-Token
     * @param accept gewünschter Antworttyp
     * @return vorbereitete Verbindung
     */
    private fun open(url: String, token: String, accept: String) = (URL(url).openConnection() as HttpURLConnection).apply {
        timeouts()
        instanceFollowRedirects = false
        setRequestProperty("Authorization", "Bearer $token")
        setRequestProperty("Accept", accept)
        setRequestProperty("X-GitHub-Api-Version", "2022-11-28")
        setRequestProperty("User-Agent", "Kronos-App")
    }

    /** Setzt Zeitlimits für Verbindung und Lesen. */
    private fun HttpURLConnection.timeouts() {
        connectTimeout = 15_000
        readTimeout = 30_000
    }

    /**
     * Liest die Antwort von GitHub.
     *
     * @param json JSON-Text
     * @return Release
     */
    private fun parse(json: String): Release = try {
        val o = JSONObject(json)
        val tag = o.getString("tag_name")
        val assets = o.optJSONArray("assets")
        val all = (0 until (assets?.length() ?: 0)).map { assets!!.getJSONObject(it) }
        // Versionierte APK, sonst die feste kronos-debug.apk aus demselben Release.
        val asset = all.firstOrNull { it.optString("name") == apkAssetName(tag) }
            ?: all.firstOrNull { it.optString("name") == "kronos-debug.apk" }
        Release(
            tag = tag,
            notes = o.optString("body").trim(),
            assetName = asset?.optString("name"),
            assetUrl = asset?.optString("url"),
            size = asset?.optLong("size") ?: 0L,
        )
    } catch (e: JSONException) {
        throw UpdateError("Unerwartete Antwort von GitHub.")
    }

    /**
     * Fehler für „kein Netz“.
     *
     * @return [UpdateError]
     */
    private fun offline() = UpdateError("Keine Verbindung zu GitHub. Netz prüfen und erneut versuchen.")

    /**
     * Übersetzt einen HTTP-Status in eine Meldung.
     *
     * @param code HTTP-Statuscode
     * @return [UpdateError]
     */
    private fun httpError(code: Int) = UpdateError(
        when (code) {
            401 -> "Token abgelehnt (ungültig oder abgelaufen). Bitte neuen Token eintragen."
            403 -> "Zugriff verweigert. Token-Rechte prüfen (Contents: Read) oder später erneut versuchen."
            404 -> "Kein Release gefunden, oder der Token darf das Repo Kronos nicht lesen."
            else -> "GitHub meldet Fehler $code. Später erneut versuchen."
        },
    )
}

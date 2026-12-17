/*
 * Automatische Update-Suche beim Start.
 */
package de.oscar.tagesplan.einstellungen.daten

import android.content.Context
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import de.oscar.tagesplan.einstellungen.logik.AutoCheckGate
import de.oscar.tagesplan.einstellungen.logik.AutoStep
import de.oscar.tagesplan.einstellungen.logik.Versions.isNewer
import kotlinx.coroutines.CancellationException

/**
 * Automatische Update-Suche beim App-Start (nur wenn der Nutzer den Schalter eingeschaltet hat).
 * Gilt für den ganzen Prozess, damit Drehen oder Neuaufbau der Activity keine zweite Abfrage auslöst.
 * Installiert wird nie still: gefunden wird nur angeboten, den Rest macht der Nutzer in Optionen → App.
 */
object AutoUpdate {
    private val gate = AutoCheckGate()

    /** Gefundene neuere Version, oder null. */
    var found by mutableStateOf<Release?>(null)

    /** Kurzer Hinweis, wenn die automatische Suche nicht ging (nur in Optionen → App sichtbar). */
    var note by mutableStateOf<String?>(null)

    /**
     * Fragt beim Start einmal nach dem neuesten Release und merkt sich das Ergebnis.
     *
     * @param context Android-Context
     */
    suspend fun runOnce(context: Context) {
        val tokens = TokenStore(context)
        when (gate.next(tokens.autoCheck, tokens.load() != null)) {
            AutoStep.Skip -> return
            AutoStep.NoToken -> note = "Automatische Suche: kein Token gespeichert."
            AutoStep.Check -> try {
                val installed = context.packageManager.getPackageInfo(context.packageName, 0).versionName.orEmpty()
                val release = GitHubUpdater.latest(tokens.load() ?: return)
                if (isNewer(release.tag, installed)) found = release
            } catch (e: CancellationException) {
                throw e
            } catch (e: Throwable) {
                // Kein Netz, Token abgelehnt …: die App nicht stören, nur leise vermerken.
                note = "Automatische Suche: ${(e as? UpdateError)?.message ?: "fehlgeschlagen."}"
            }
        }
    }
}

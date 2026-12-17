/*
 * App-weite Initialisierung beim Prozessstart.
 */
package de.oscar.tagesplan

import android.app.Application
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.logik.Currency

/** Setzt beim Prozessstart das Währungszeichen, damit auch Sperrbildschirm-Karte und Benachrichtigungen es kennen. */
class KronosApplication : Application() {
    /** Liest beim Prozessstart die gewählte Währung. */
    override fun onCreate() {
        super.onCreate()
        Currency.symbol = KitchenStore(this).currency
    }
}

package de.oscar.tagesplan

import android.app.Application
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.logic.Currency

/** Setzt beim Prozessstart das Währungszeichen, damit auch Sperrbildschirm-Karte und Benachrichtigungen es kennen. */
class KronosApplication : Application() {
    override fun onCreate() {
        super.onCreate()
        Currency.symbol = KitchenStore(this).currency
    }
}

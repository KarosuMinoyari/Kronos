/*
 * Sperrbildschirm „Mach morgen weiter“.
 */
package de.oscar.tagesplan.nachtmodus.ui

import android.app.Activity
import android.content.Intent
import android.graphics.Color
import android.os.Bundle
import android.view.Gravity
import android.widget.Button
import android.widget.LinearLayout
import android.widget.TextView
import de.oscar.tagesplan.global.logik.PlanClock.formatClock
import de.oscar.tagesplan.nachtmodus.logik.nightEnd

/** Vollbild statt der gesperrten App. Eine Activity, damit Anrufe und Notruf darüber erscheinen. */
class BlockActivity : Activity() {
    /**
     * Baut die Sperr-Ansicht auf.
     *
     * @param savedInstanceState gesicherter Zustand der Activity
     */
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        val pad = (32 * resources.displayMetrics.density).toInt()
        /**
         * Erzeugt eine zentrierte Textzeile.
         *
         * @param value angezeigter Text
         * @param size Größe
         * @param color Textfarbe
         * @return Ansicht
         */
        fun text(value: String, size: Float, color: Int) = TextView(this).apply {
            text = value
            textSize = size
            setTextColor(color)
            gravity = Gravity.CENTER
            setPadding(0, 0, 0, pad / 2)
        }
        /**
         * Erzeugt einen Knopf.
         *
         * @param label Beschriftung
         * @param onClick wird beim Antippen aufgerufen
         * @return Ansicht
         */
        fun button(label: String, onClick: () -> Unit) = Button(this).apply { text = label; setOnClickListener { onClick() } }
        setContentView(LinearLayout(this).apply {
            orientation = LinearLayout.VERTICAL
            gravity = Gravity.CENTER
            setBackgroundColor(Color.BLACK)
            setPadding(pad, pad, pad, pad)
            addView(text("Mach morgen weiter", 30f, Color.WHITE))
            addView(text("Apps sind bis ${formatClock(nightEnd(context))} gesperrt.\nTelefon, Wecker und Notruf bleiben offen.", 16f, Color.GRAY))
            addView(button("Startbildschirm") { home() })
            addView(button("Telefon") { runCatching { startActivity(Intent(Intent.ACTION_DIAL)) } })
        })
    }

    /** Zurück führt zum Startbildschirm. */
    @Deprecated("Zurück führt nie in die gesperrte App")
    override fun onBackPressed() = home()

    /** Öffnet den Startbildschirm. */
    private fun home() {
        startActivity(Intent(Intent.ACTION_MAIN).addCategory(Intent.CATEGORY_HOME).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
        finish()
    }

    /** Schließt sich, sobald sie nicht mehr sichtbar ist. */
    override fun onStop() {
        super.onStop()
        finish()
    }
}

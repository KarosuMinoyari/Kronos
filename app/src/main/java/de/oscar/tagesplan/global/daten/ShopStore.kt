/*
 * Speichert Käufe und gewähltes Aussehen.
 */
package de.oscar.tagesplan.global.daten

import android.content.Context
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_AUTO
import de.oscar.tagesplan.global.logik.ShopOptions.DefaultFps
import de.oscar.tagesplan.global.logik.ShopOptions.validFps
import de.oscar.tagesplan.global.logik.ShopState
import java.time.LocalDate

/**
 * Gekaufte Artikel, gewählter Rahmen, gewählte Rahmenfarbe, Bewegungs-Schalter und Bildrate, lokal gespeichert.
 *
 * @param context Android-Context
 */
class ShopStore(context: Context) {
    private val prefs = context.getSharedPreferences("shop", Context.MODE_PRIVATE)

    /**
     * Lädt Käufe und Auswahl.
     *
     * @return Shop-Stand
     */
    fun load() = ShopState(
        owned = prefs.getStringSet("owned", null).orEmpty().toSet(),
        frame = prefs.getString("frame", null) ?: DefaultFrameId,
        color = prefs.getString("color", null) ?: DefaultColorId,
        background = prefs.getString("background", null) ?: DefaultBackgroundId,
        backgroundOn = prefs.getBoolean("backgroundOn", true),
        motion = prefs.getBoolean("motion", true),
        fps = validFps(prefs.getInt("fps", DefaultFps)),
        effectUntil = pairs("effectUntil").mapNotNull { (k, v) -> runCatching { LocalDate.parse(v) }.getOrNull()?.let { k to it } }.toMap(),
        effectChoice = prefs.getString("effectChoice", null) ?: EFFECT_AUTO,
        effectLevel = pairs("effectLevel").mapNotNull { (k, v) -> v.toIntOrNull()?.let { k to it } }.toMap(),
        frameLevel = pairs("frameLevel").mapNotNull { (k, v) -> v.toIntOrNull()?.let { k to it } }.toMap(),
    )

    // Gespeichert als Menge "id=wert".
    /**
     * Liest Einträge der Form „ID=Wert“.
     *
     * @param key Schlüssel
     * @return Liste aus Paaren
     */
    private fun pairs(key: String) =
        prefs.getStringSet(key, null).orEmpty().mapNotNull { e -> e.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }

    /**
     * Speichert Käufe und Auswahl.
     *
     * @param state Shop-Stand, der gespeichert wird
     */
    fun save(state: ShopState) {
        prefs.edit()
            .putStringSet("owned", state.owned)
            .putString("frame", state.frame)
            .putString("color", state.color)
            .putString("background", state.background)
            .putBoolean("backgroundOn", state.backgroundOn)
            .putBoolean("motion", state.motion)
            .putInt("fps", state.fps)
            .putStringSet("effectUntil", state.effectUntil.map { (k, v) -> "$k=$v" }.toSet())
            .putString("effectChoice", state.effectChoice)
            .putStringSet("effectLevel", state.effectLevel.map { (k, v) -> "$k=$v" }.toSet())
            .putStringSet("frameLevel", state.frameLevel.map { (k, v) -> "$k=$v" }.toSet())
            .apply()
    }
}

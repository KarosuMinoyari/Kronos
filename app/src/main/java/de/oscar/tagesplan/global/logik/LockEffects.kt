/*
 * Sperrbildschirm-Effekte: Freischaltung, Laufzeit, Stufen.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.logik.BoltMath.boltPulses
import de.oscar.tagesplan.global.logik.EffectLook.effectLayers
import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Effekte auf der Sperrbildschirm-Karte. [id] nie ändern (gespeichert, gleich der Shop-ID).
 * Seit 1.31.0 schaltet die Streak keine Effekte mehr frei: es gibt sie nur noch im Shop gegen Punkte ([EFFECT_RENT_DAYS] Tage).
 */
enum class LockEffect(val id: String, val title: String) {
    Frost("fx_frost", "Frost"),
    Waves("fx_flames", "Wellen"), // hieß bis 1.24 „Flammen“; ID bleibt, damit Käufe und Stufen gelten
    Lightning("fx_lightning", "Blitze"),
    Glitch("fx_glitch", "Glitch"),
    Flames("fx_fire", "Flammen"); // seit 1.25.0, Flammenrand aus Textur

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
    }
}

/** Sperrbildschirm-Effekte: Freischaltung, Laufzeit, Stufen. */
object LockEffects {
    /** Kauf im Shop gilt so viele Tage (Kauftag mitgezählt). */
    const val EFFECT_RENT_DAYS = 3L

    /** Preis für 3 Tage, für alle Effekte gleich und günstig. */
    const val EFFECT_RENT_PRICE = 25

    /** Stärkste Stufe; Stufe 1 hat jeder Effekt von Anfang an. */
    const val EFFECT_MAX_LEVEL = 3

    /** Preis des Upgrades auf Stufe 2 bzw. 3 (Index = Zielstufe - 2). */
    val EFFECT_UPGRADE_PRICES = listOf(60, 150)

    /** Wahl in Optionen → Grafik: automatisch (stärkster verfügbarer), aus oder ein bestimmter Effekt. */
    const val EFFECT_AUTO = "auto"

    const val EFFECT_OFF = "off"

    private val COUNT_WORDS = listOf("null", "eine", "zwei", "drei", "vier", "fünf")

    /** Gekauft und noch nicht abgelaufen: gilt bis einschließlich dem Tag vor [until]. */
    fun rentActive(until: LocalDate?, today: LocalDate) = until != null && today.isBefore(until)

    /** Resttage eines Kaufs (heute mitgezählt), 0 = abgelaufen. */
    fun rentDaysLeft(until: LocalDate?, today: LocalDate): Long = if (until == null) 0 else ChronoUnit.DAYS.between(today, until).coerceAtLeast(0)

    /** Neues Ablaufdatum nach einem Kauf: läuft noch einer, wird verlängert, sonst ab heute. */
    fun rentUntilAfterPurchase(until: LocalDate?, today: LocalDate): LocalDate =
        (if (rentActive(until, today)) until!! else today).plusDays(EFFECT_RENT_DAYS)

    /**
     * Der Effekt, der auf der Karte läuft: bei [EFFECT_AUTO] der letzte gekaufte und noch laufende (Reihenfolge der
     * Liste), bei [EFFECT_OFF] keiner, sonst der gewählte, falls gekauft und nicht abgelaufen.
     */
    fun activeEffect(choice: String, rentUntil: Map<String, LocalDate>, today: LocalDate): LockEffect? {
        fun available(e: LockEffect) = rentActive(rentUntil[e.id], today)
        return when (choice) {
            EFFECT_OFF -> null
            EFFECT_AUTO -> LockEffect.entries.lastOrNull(::available)
            else -> LockEffect.of(choice)?.takeIf(::available)
        }
    }

    /** Beschriftung einer Stufe: „Stufe 3: drei Schichten“ (Blitze: Pulse, Glitch nur die Stufe). */
    fun effectLevelLabel(effect: LockEffect, level: Int): String {
        val l = level.coerceIn(1, EFFECT_MAX_LEVEL)
        return when (effect) {
            LockEffect.Lightning -> "Stufe $l: ${countWord(boltPulses(l))} Pulse"
            LockEffect.Glitch -> "Stufe $l"
            else -> effectLayers(effect, l).size.let { "Stufe $l: ${countWord(it)} ${if (it == 1) "Schicht" else "Schichten"}" }
        }
    }

    /** „Stufe 2: zwei Schichten“ für Hintergründe. */
    fun layerLabel(level: Int, layers: Int) = "Stufe $level: ${countWord(layers)} ${if (layers == 1) "Schicht" else "Schichten"}"

    /** Preis für das nächste Upgrade von [level], oder null, wenn schon die stärkste Stufe. */
    fun upgradePrice(level: Int): Int? = EFFECT_UPGRADE_PRICES.getOrNull(level.coerceAtLeast(1) - 1)

    private fun countWord(n: Int) = COUNT_WORDS.getOrElse(n) { "$n" }
}

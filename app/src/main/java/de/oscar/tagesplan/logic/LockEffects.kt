package de.oscar.tagesplan.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit

/**
 * Effekte auf der Sperrbildschirm-Karte. [id] nie ändern (gespeichert, gleich der Shop-ID).
 * [unlockStreak]: ab so vielen Tagen Streak ist der Effekt frei, solange die Streak hält.
 */
enum class LockEffect(val id: String, val title: String, val unlockStreak: Int) {
    Frost("fx_frost", "Frost", 3),
    Flames("fx_flames", "Flammen", 7),
    Lightning("fx_lightning", "Blitze", 14),
    Glitch("fx_glitch", "Glitch", 30);

    companion object {
        fun of(id: String?) = entries.firstOrNull { it.id == id }
    }
}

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

/** Gekauft und noch nicht abgelaufen: gilt bis einschließlich dem Tag vor [until]. */
fun rentActive(until: LocalDate?, today: LocalDate) = until != null && today.isBefore(until)

/** Resttage eines Kaufs (heute mitgezählt), 0 = abgelaufen. */
fun rentDaysLeft(until: LocalDate?, today: LocalDate): Long = if (until == null) 0 else ChronoUnit.DAYS.between(today, until).coerceAtLeast(0)

/** Neues Ablaufdatum nach einem Kauf: läuft noch einer, wird verlängert, sonst ab heute. */
fun rentUntilAfterPurchase(until: LocalDate?, today: LocalDate): LocalDate =
    (if (rentActive(until, today)) until!! else today).plusDays(EFFECT_RENT_DAYS)

fun unlockedByStreak(effect: LockEffect, streak: Int) = streak >= effect.unlockStreak

/** Verfügbar heute: durch die Streak freigeschaltet oder gekauft und nicht abgelaufen. */
fun effectAvailable(effect: LockEffect, streak: Int, until: LocalDate?, today: LocalDate) =
    unlockedByStreak(effect, streak) || rentActive(until, today)

/**
 * Der Effekt, der auf der Karte läuft: bei [EFFECT_AUTO] der stärkste verfügbare (höchste Streak-Stufe), bei
 * [EFFECT_OFF] keiner, sonst der gewählte, falls verfügbar. Nicht (mehr) verfügbar = kein Effekt.
 */
fun activeEffect(choice: String, streak: Int, rentUntil: Map<String, LocalDate>, today: LocalDate): LockEffect? {
    fun available(e: LockEffect) = effectAvailable(e, streak, rentUntil[e.id], today)
    return when (choice) {
        EFFECT_OFF -> null
        EFFECT_AUTO -> LockEffect.entries.lastOrNull(::available)
        else -> LockEffect.of(choice)?.takeIf(::available)
    }
}

/** Preis für das nächste Upgrade von [level], oder null, wenn schon die stärkste Stufe. */
fun upgradePrice(level: Int): Int? = EFFECT_UPGRADE_PRICES.getOrNull(level.coerceAtLeast(1) - 1)

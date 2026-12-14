package de.oscar.tagesplan.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.min
import kotlin.math.roundToInt

/**
 * Effekte auf der Sperrbildschirm-Karte. [id] nie ändern (gespeichert, gleich der Shop-ID).
 * [unlockStreak]: ab so vielen Tagen Streak ist der Effekt frei, solange die Streak hält.
 */
enum class LockEffect(val id: String, val title: String, val unlockStreak: Int) {
    Frost("fx_frost", "Frost", 3),
    Waves("fx_flames", "Wellen", 7), // hieß bis 1.24 „Flammen“; ID bleibt, damit Käufe und Freischaltungen gelten
    Lightning("fx_lightning", "Blitze", 14),
    Glitch("fx_glitch", "Glitch", 30),
    Flames("fx_fire", "Flammen", 50); // seit 1.25.0, Flammenrand aus Textur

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

/*
 * Stärke der Effekte je Upgrade-Stufe (seit 1.24.0): Deckkraft-Faktor, Randtiefe als Anteil der kürzeren Kartenseite,
 * Anzahl-Faktor (Flammenzungen, Funken, Blitzbahnen, Kristalle, Störstreifen). Jede Stufe steigert alle drei.
 */
data class EffectStrength(val alpha: Float, val depth: Float, val count: Float)

val EFFECT_STRENGTHS = listOf(
    EffectStrength(alpha = 0.6f, depth = 0.09f, count = 1f),
    EffectStrength(alpha = 0.8f, depth = 0.13f, count = 1.6f),
    EffectStrength(alpha = 1f, depth = 0.17f, count = 2.3f),
)

/** Höchstens so tief (Anteil der kürzeren Seite) reicht ein Effekt vom Rand hinein; die Mitte bleibt frei. */
const val EFFECT_MAX_DEPTH = 0.2f
/** Wellen und Flammen (rundherum) reichen etwas weiter hinein als der Randstreifen der anderen Effekte. */
const val FLAME_HEIGHT_FACTOR = 1.25f

fun effectStrength(level: Int) = EFFECT_STRENGTHS[level.coerceIn(1, EFFECT_MAX_LEVEL) - 1]

/** Randstreifen in px für eine Karte von [w] × [h]: folgt der kürzeren Seite, sieht gedreht gleich aus. */
fun effectBand(level: Int, w: Float, h: Float) = min(w, h) * effectStrength(level).depth

fun flameHeight(level: Int, w: Float, h: Float) = effectBand(level, w, h) * FLAME_HEIGHT_FACTOR

/** Anzahl der Elemente auf [level] bei [base] Elementen auf Stufe 1. */
fun effectCount(base: Int, level: Int) = (base * effectStrength(level).count).roundToInt()

/** Glattes Wertrauschen 0..1: gleiche Eingabe = gleicher Wert, stetig (für züngelnde Flammen, wandernde Blitze). */
fun noise1(x: Float, seed: Int = 0): Float {
    val i = floor(x).toInt()
    val f = x - i
    val s = f * f * (3 - 2 * f)
    val a = hash01(i, seed)
    return a + (hash01(i + 1, seed) - a) * s
}

/** Mehrere Rausch-Oktaven überlagert, 0..1. */
fun fbm(x: Float, seed: Int = 0) = noise1(x, seed) * 0.6f + noise1(x * 2.13f, seed + 7) * 0.3f + noise1(x * 4.37f, seed + 13) * 0.1f

private fun hash01(i: Int, seed: Int): Float {
    var n = i * 374761393 + seed * 668265263
    n = (n xor (n ushr 13)) * 1274126177
    n = n xor (n ushr 16)
    return (n and 0x7fffffff) / 2147483647f
}

/**
 * Rauschen, das sich nach [period] nahtlos wiederholt (für Effekte, die rundherum um die Karte laufen: kein Sprung
 * an der Ecke, wo der Rand sich schließt). Im letzten Zehntel wird zum Anfang übergeblendet.
 */
fun loopNoise(x: Float, period: Float, seed: Int = 0): Float {
    val p = ((x % period) + period) % period
    val from = period * 0.9f
    if (p < from) return fbm(p, seed)
    val b = (p - from) / (period - from)
    val s = b * b * (3 - 2 * b)
    return fbm(p, seed) * (1 - s) + fbm(p - period, seed) * s
}

/**
 * Takt der Blitze: die Form wird alle 2 bis 4 Bilder neu gewürfelt (ruckartiges Zucken). Je 12 Bilder ein Block mit
 * einem von sechs Mustern aus vier Schritten der Länge 2..4; Ergebnis = fortlaufende Schrittnummer zum Bild [frame].
 */
private val BOLT_PATTERNS = listOf(intArrayOf(3, 3, 3, 3), intArrayOf(2, 3, 3, 4), intArrayOf(4, 2, 3, 3), intArrayOf(2, 2, 4, 4), intArrayOf(3, 4, 2, 3), intArrayOf(4, 4, 2, 2))

fun boltStep(frame: Long): Long {
    val block = Math.floorDiv(frame, 12L)
    val pattern = BOLT_PATTERNS[(hash01(block.toInt(), 77) * BOLT_PATTERNS.size).toInt().coerceAtMost(BOLT_PATTERNS.size - 1)]
    var left = Math.floorMod(frame, 12L).toInt()
    pattern.forEachIndexed { i, len ->
        if (left < len) return block * 4 + i
        left -= len
    }
    return block * 4 + pattern.size - 1
}

/** Flammenzungen je Kante: Stufe 1..3 steigert die Dichte (mehr, enger stehende Zungen). */
fun flameTongues(edgeLength: Float, tongueWidth: Float, level: Int) = maxOf(2, (edgeLength / tongueWidth * effectStrength(level).count).roundToInt())

package de.oscar.tagesplan.logic

import java.time.LocalDate
import java.time.temporal.ChronoUnit
import kotlin.math.floor
import kotlin.math.max
import kotlin.math.min
import kotlin.math.roundToInt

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

private val COUNT_WORDS = listOf("null", "eine", "zwei", "drei", "vier", "fünf")
private fun countWord(n: Int) = COUNT_WORDS.getOrElse(n) { "$n" }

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

/*
 * Stärke der Effekte je Upgrade-Stufe (seit 1.24.0): Deckkraft-Faktor, Randtiefe als Anteil der kürzeren Kartenseite,
 * Anzahl-Faktor (Flammenzungen, Funken, Blitzbahnen, Kristalle, Störstreifen). Jede Stufe steigert alle drei.
 */
data class EffectStrength(val alpha: Float, val depth: Float, val count: Float)

// Seit 1.27.0 Rahmentiefe 30 % größer (0,09/0,13/0,17 → ×1,3), gedeckelt durch EFFECT_MAX_DEPTH und EFFECT_MAX_REACH.
val EFFECT_STRENGTHS = listOf(
    EffectStrength(alpha = 0.6f, depth = 0.117f, count = 1f),
    EffectStrength(alpha = 0.8f, depth = 0.169f, count = 1.6f),
    EffectStrength(alpha = 1f, depth = 0.221f, count = 2.3f),
)

/** Höchstens so tief (Anteil der kürzeren Seite) reicht der Randstreifen eines Effekts; die Mitte bleibt frei. */
const val EFFECT_MAX_DEPTH = 0.25f
/** Obergrenze für jeden Effekt einschließlich Wellen und Flammen (Anteil der kürzeren Seite je Rand). */
const val EFFECT_MAX_REACH = 0.28f
/** Wellen und Flammen (rundherum) reichen etwas weiter hinein als der Randstreifen der anderen Effekte. */
const val FLAME_HEIGHT_FACTOR = 1.25f
/**
 * Deckkraft von Wellen, Flammen, Frost und Glitch seit 1.27.0 um ein Drittel gesenkt, damit Leiste und Text lesbar
 * bleiben (Stufen steigern weiter, auf niedrigerem Niveau). Blitze sind fast überall durchsichtig und bleiben voll.
 */
const val EFFECT_SOFT_ALPHA = 0.67f

fun effectStrength(level: Int) = EFFECT_STRENGTHS[level.coerceIn(1, EFFECT_MAX_LEVEL) - 1]

/** Deckkraft-Faktor eines Effekts auf [level] (zentral: Stufe × Dämpfung je Effekt). */
fun effectAlpha(effect: LockEffect, level: Int) = effectStrength(level).alpha * when (effect) {
    LockEffect.Lightning -> 1f
    LockEffect.Flames -> EFFECT_SOFT_ALPHA * FLAME_ALPHA
    LockEffect.Waves -> EFFECT_SOFT_ALPHA * WAVE_ALPHA
    else -> EFFECT_SOFT_ALPHA
}

/** Flammen seit 1.30.0 noch etwas durchsichtiger (Faktor auf [EFFECT_SOFT_ALPHA]). */
const val FLAME_ALPHA = 0.8f
/** Wellen seit 1.30.0 noch etwas durchsichtiger (Faktor auf [EFFECT_SOFT_ALPHA]). */
const val WAVE_ALPHA = 0.8f

/**
 * Eine Rahmenschicht (seit 1.30.0): [inset] Abstand vom Rand und [size] Tiefe, beide als Anteil der Rahmentiefe
 * ([effectDepth]); [alpha] Deckkraft-Faktor, [speed] Tempo-Faktor, [phase] Zeitversatz in s. Schicht 0 = der bisherige
 * Rahmen; weitere liegen gestaffelt weiter innen, kleiner und durchsichtiger, mit eigenem Tempo und eigener Phase.
 * inset + size ≤ 1: alle Schichten zusammen bleiben innerhalb der gedeckelten Rahmentiefe.
 */
data class EffectLayer(val inset: Float, val size: Float, val alpha: Float, val speed: Float, val phase: Float)

val EFFECT_LAYERS = listOf(
    EffectLayer(inset = 0f, size = 1f, alpha = 1f, speed = 1f, phase = 0f),
    EffectLayer(inset = 0.22f, size = 0.62f, alpha = 0.6f, speed = 1.3f, phase = 7.3f),
    EffectLayer(inset = 0.40f, size = 0.45f, alpha = 0.38f, speed = 0.8f, phase = 13.1f),
)
/** Weiches Einblenden am äußeren Rand einer inneren Schicht (Anteil der Rahmentiefe), keine harte Kante. */
const val EFFECT_LAYER_FADE = 0.15f

/** Schichten je Stufe: 1/2/3 für Wellen, Flammen und Frost; Blitze (Pulse) und Glitch bleiben einschichtig. */
fun effectLayers(effect: LockEffect, level: Int): List<EffectLayer> =
    if (effect == LockEffect.Lightning || effect == LockEffect.Glitch) EFFECT_LAYERS.take(1)
    else EFFECT_LAYERS.take(level.coerceIn(1, EFFECT_MAX_LEVEL))

/** Randstreifen in px für eine Karte von [w] × [h]: folgt der kürzeren Seite, sieht gedreht gleich aus. */
fun effectBand(level: Int, w: Float, h: Float) = min(w, h) * min(effectStrength(level).depth, EFFECT_MAX_DEPTH)

fun flameHeight(level: Int, w: Float, h: Float) = min(effectBand(level, w, h) * FLAME_HEIGHT_FACTOR, min(w, h) * EFFECT_MAX_REACH)

/** Sichtbare Rahmentiefe eines Effekts (Wellen und Flammen höher als der Randstreifen). */
fun effectDepth(effect: LockEffect, level: Int, w: Float, h: Float) =
    if (effect == LockEffect.Waves || effect == LockEffect.Flames) flameHeight(level, w, h) else effectBand(level, w, h)

/** Abstand der Sanduhr zur Innenkante des Effektrahmens (dp). */
const val BAR_EFFECT_GAP = 8f

/**
 * Abstand der Sanduhr vom Rand ihrer Fläche (alles in dp). Ohne Effekt [base] (alte Lage). Mit Effekt liegt sie ganz
 * innerhalb des Effektrahmens: Rahmentiefe (gemessen vom Bildschirmrand, Bildschirm [w] × [h]) plus [BAR_EFFECT_GAP],
 * abzüglich [inset] (Abstand der Fläche zum Bildschirmrand, sichere Fläche); nie näher am Rand als [base].
 */
fun barInset(effect: LockEffect?, level: Int, w: Float, h: Float, inset: Float, base: Float): Float =
    if (effect == null) base else max(base, effectDepth(effect, level, w, h) + BAR_EFFECT_GAP - inset)

/** Mindestens so viele Blitz-Pulse laufen gleichzeitig (seit 1.29.1; zwei = genau gegenüber). */
const val BOLT_MIN_PULSES = 2

/** Anzahl der Blitz-Pulse je Stufe: 2/3/4, immer mit gleichen Abständen rundherum ([pulseHead]). */
fun boltPulses(level: Int) = BOLT_MIN_PULSES + level.coerceIn(1, EFFECT_MAX_LEVEL) - 1

/** Ausklingen hinter dem Puls seit 1.29.1 doppelt so lang wie vorher (8/12/16 % des Umfangs). */
const val BOLT_TRAIL_FACTOR = 2f

/** Länge des Pulses (abklingender Schweif) als Anteil des Umfangs je Stufe: 16/24/32 %. */
fun boltTrail(level: Int) = (0.08f + 0.04f * (level.coerceIn(1, EFFECT_MAX_LEVEL) - 1)) * BOLT_TRAIL_FACTOR

/** Blitz-Textur seit 1.29.1 so viel größer (Dicke und Kachellänge); bleibt innerhalb des gedeckelten Randstreifens. */
const val BOLT_TEXTURE_SCALE = 1.28f

/** Dicke der Blitz-Bahn (heller Kern) in px bei Randstreifen [band]. */
fun boltThickness(level: Int, band: Float) = band * (0.42f + 0.12f * level.coerceIn(1, EFFECT_MAX_LEVEL)) * BOLT_TEXTURE_SCALE

/** Anteil der Textur-Dicke, der seit 1.34.0 im Bild liegt; der Rest ragt über den Bildschirmrand hinaus. */
const val BOLT_VISIBLE_SHARE = 0.65f

/** Mittellinie der Blitz-Bahn vom äußeren Rand: nur [BOLT_VISIBLE_SHARE] der Textur sind im Bild. */
fun boltLine(level: Int, band: Float) = boltThickness(level, band) * (BOLT_VISIBLE_SHARE - 0.5f)

/** Bildrate der Blitz-Pulse (seit 1.34.0, die anderen Effekte bleiben bei [EFFECT_FPS]). */
const val BOLT_FPS = 45
/** Höchste Bildrate der übrigen Effekte. */
const val EFFECT_FPS = 30
/** Wackelbilder pro Sekunde (jedes hält drei Bilder lang). */
const val BOLT_WOBBLE_FPS = 15
/** Scheiben je Kachel: feiner = weichere Pulsbewegung (bis 1.33.0 sechs). */
const val BOLT_SLICES = 12
/** Bahnen des Blitz-Sheets, deren Enden auf gleicher Höhe liegen (nahtlose Übergänge; die mittlere passt nicht). */
val BOLT_JOIN_ROWS = listOf(0, 2)

/** Bildrate eines Effekts bei der Einstellung „Flüssigkeit“ [fps]: „Sparsam“ bleibt sparsam. */
fun effectFps(effect: LockEffect, fps: Int) =
    if (effect == LockEffect.Lightning && fps >= DefaultFps) BOLT_FPS else minOf(fps, EFFECT_FPS)

/** Deckkraft des Leuchtens (breiter Durchgang in Akzentfarbe) relativ zum Kern; bis 1.29.0 0,75. */
const val BOLT_GLOW_ALPHA = 1f
/** Deckkraft des Randscheins am Pulskopf; bis 1.29.0 0,32. */
const val BOLT_HEAD_GLOW_ALPHA = 0.6f
/** Radius des Randscheins am Pulskopf relativ zu vorher. */
const val BOLT_HEAD_GLOW_SCALE = 1.3f

/** Dauer einer Runde eines Pulses um die ganze Karte in Sekunden. */
const val BOLT_LAP_SECONDS = 4.5f

/** Lage des Kopfs von Puls [index] (von [count]) auf dem Umfang [perimeter] zur Zeit [t]: zyklisch, gleichmäßig versetzt. */
fun pulseHead(t: Float, index: Int, count: Int, perimeter: Float): Float {
    val lap = t / BOLT_LAP_SECONDS + index.toFloat() / count
    return (lap - floor(lap)) * perimeter
}

/**
 * Sichtbarkeit der Blitz-Textur an Stelle [s] des Umfangs bei Pulskopf [head]: direkt am Kopf schlagartig 1, davor 0,
 * dahinter weich abklingend bis 0 nach [trail]; sonst ganz durchsichtig.
 */
fun pulseAlpha(s: Float, head: Float, trail: Float, perimeter: Float): Float {
    val behind = (((head - s) % perimeter) + perimeter) % perimeter
    if (behind > trail) return 0f
    val k = 1f - behind / trail
    return k * k
}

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

/** Flammenzungen je Kante: Stufe 1..3 steigert die Dichte (mehr, enger stehende Zungen). */
fun flameTongues(edgeLength: Float, tongueWidth: Float, level: Int) = maxOf(2, (edgeLength / tongueWidth * effectStrength(level).count).roundToInt())

/** Wellenlänge der Wellen in dp, in allen Stufen gleich (1.27.1: 88 dp = doppelt so lang wie 44; seit 1.30.0 weitere 36 %). */
const val WAVE_LENGTH_DP = 120f
/** Bis 1.27.0 genutzte Wellenlänge (Stufe 1); Bezug, damit die Wellenberge gleich schnell wandern wie vorher. */
const val WAVE_LENGTH_OLD_DP = 44f

/** Ganzzahlige Anzahl Wellenberge rundherum (Kontur schließt sich ohne Naht) für eine Schicht mit Breitenfaktor [factor]. */
fun waveCount(perimeterDp: Float, factor: Float) = maxOf(4, (perimeterDp / (WAVE_LENGTH_DP * factor)).roundToInt())

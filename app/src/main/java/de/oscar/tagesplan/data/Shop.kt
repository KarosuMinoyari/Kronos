package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.DefaultFps
import de.oscar.tagesplan.logic.EFFECT_AUTO
import de.oscar.tagesplan.logic.EFFECT_RENT_PRICE
import java.time.LocalDate
import de.oscar.tagesplan.logic.ShopState
import de.oscar.tagesplan.logic.validFps

enum class ShopCategory(val title: String) { Frame("Kartenrahmen"), Color("Rahmenfarben"), Background("Hintergründe"), Effect("Sperrbildschirm-Effekte") }

/** Artikel im Shop. Die [id] nie ändern (gespeichert). Preis 0 = gratis, gilt immer als gekauft. */
data class ShopItem(val id: String, val name: String, val price: Int, val category: ShopCategory, val hint: String? = null)

const val DefaultFrameId = "frame_line"
const val DefaultColorId = "color_cyan"
const val DefaultBackgroundId = "bg_plain"

/** Alle Artikel. Erweitern: Zeile hinzufügen (neue Kategorie in [ShopCategory]). Rahmen nach Stufe sortiert. */
val ShopItems: List<ShopItem> = listOf(
    ShopItem(DefaultFrameId, "Linie", 0, ShopCategory.Frame, "Schlichte Haarlinie"),
    ShopItem("frame_bevel", "Fase", 40, ShopCategory.Frame, "Abgeschrägte Ecken"),
    ShopItem("frame_double", "Doppel", 150, ShopCategory.Frame, "Doppelte Linie, leuchtet"),
    ShopItem("frame_segment", "Segment", 250, ShopCategory.Frame, "Segmentierte Kontur, pulsiert"),
    ShopItem("frame_prism", "Prisma", 400, ShopCategory.Frame, "Umlaufender Glanz"),
    ShopItem("frame_counter", "Gegenlauf", 600, ShopCategory.Frame, "Zwei Konturen, Glanz läuft gegeneinander"),
    ShopItem("frame_sparks", "Funken", 800, ShopCategory.Frame, "Lichtpunkte wandern, Ecken pulsieren"),
    ShopItem("frame_spectrum", "Spektrum", 1100, ShopCategory.Frame, "Glanz im Verlauf zur Nachbarfarbe"),
    ShopItem("frame_holo", "Hologramm", 1500, ShopCategory.Frame, "Baut sich auf, Scanlinie, leichtes Flimmern"),
    // Rahmenfarben: Farbtöne stehen in ui/CardPaint.kt (gleiche IDs). Einfarbig günstig, Verläufe teurer, Regenbogen zuletzt.
    ShopItem(DefaultColorId, "Cyan", 0, ShopCategory.Color, "Einfarbig, Standard"),
    ShopItem("color_white", "Weiß", 30, ShopCategory.Color, "Einfarbig"),
    ShopItem("color_violet", "Violett", 30, ShopCategory.Color, "Einfarbig"),
    ShopItem("color_orange", "Orange", 30, ShopCategory.Color, "Einfarbig"),
    ShopItem("color_green", "Grün", 30, ShopCategory.Color, "Einfarbig"),
    ShopItem("color_red", "Rot", 30, ShopCategory.Color, "Einfarbig"),
    ShopItem("grad_lagoon", "Lagune", 120, ShopCategory.Color, "Verlauf Blau – Türkis – Grün"),
    ShopItem("grad_candy", "Bonbon", 120, ShopCategory.Color, "Verlauf Hellblau – Pink"),
    ShopItem("grad_sunset", "Sonnenuntergang", 160, ShopCategory.Color, "Verlauf Rot – Orange – Gelb"),
    ShopItem("grad_nebula", "Nebel", 160, ShopCategory.Color, "Verlauf Violett – Magenta"),
    ShopItem("grad_spring", "Frühling", 160, ShopCategory.Color, "Verlauf Grün – Gelb"),
    ShopItem("grad_chrome", "Chrom", 200, ShopCategory.Color, "Verlauf Silber – Weiß"),
    ShopItem("grad_rainbow", "Regenbogen", 350, ShopCategory.Color, "Alle Farben, läuft mit dem Glanz"),
    // Hintergründe für Heute und Karte: gezeichnet in ui/Backdrop.kt (gleiche IDs). Sehr gedimmt, rieseln langsam.
    ShopItem(DefaultBackgroundId, "Schlicht", 0, ShopCategory.Background, "Ruhiger Verlauf von oben"),
    ShopItem("bg_rain", "Regen", 60, ShopCategory.Background, "Feine Linien fallen langsam"),
    ShopItem("bg_particles", "Partikel", 100, ShopCategory.Background, "Lichtpunkte sinken und funkeln"),
    ShopItem("bg_grid", "Raster", 150, ShopCategory.Background, "Punktraster, ein heller Streifen wandert"),
    ShopItem("bg_aurora", "Aurora", 250, ShopCategory.Background, "Weiche Lichtbänder ziehen vorbei"),
    // Effekte auf der Karte (gezeichnet in ui/LockEffectFx.kt, IDs = LockEffect.id): immer kaufbar, gelten 3 Tage.
    ShopItem("fx_frost", "Frost", EFFECT_RENT_PRICE, ShopCategory.Effect, "Eiskristalle an den Rändern"),
    ShopItem("fx_flames", "Wellen", EFFECT_RENT_PRICE, ShopCategory.Effect, "Weiche Wellen rund um den Rand"),
    ShopItem("fx_lightning", "Blitze", EFFECT_RENT_PRICE, ShopCategory.Effect, "Zuckende Blitze ziehen um den Rand"),
    ShopItem("fx_glitch", "Glitch", EFFECT_RENT_PRICE, ShopCategory.Effect, "Kurze Bildstörungen am Rand"),
    ShopItem("fx_fire", "Flammen", EFFECT_RENT_PRICE, ShopCategory.Effect, "Lodernder Flammenrand rundherum"),
)

/** Aus dem Shop entfernte Artikel mit ihrem Kaufpreis: wer sie besitzt, bekommt die Punkte zurück. */
val RetiredItems: Map<String, Int> = mapOf("frame_bracket" to 80)

val Frames: List<ShopItem> = ShopItems.filter { it.category == ShopCategory.Frame }
val CardColors: List<ShopItem> = ShopItems.filter { it.category == ShopCategory.Color }
val Backgrounds: List<ShopItem> = ShopItems.filter { it.category == ShopCategory.Background }

/** Gekaufte Artikel, gewählter Rahmen, gewählte Rahmenfarbe, Bewegungs-Schalter und Bildrate, lokal gespeichert. */
class ShopStore(context: Context) {
    private val prefs = context.getSharedPreferences("shop", Context.MODE_PRIVATE)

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
    private fun pairs(key: String) =
        prefs.getStringSet(key, null).orEmpty().mapNotNull { e -> e.split('=', limit = 2).takeIf { it.size == 2 }?.let { it[0] to it[1] } }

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

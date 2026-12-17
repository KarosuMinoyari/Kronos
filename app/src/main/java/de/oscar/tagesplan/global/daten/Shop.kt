/*
 * Katalog der Shop-Artikel.
 */
package de.oscar.tagesplan.global.daten

import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_RENT_PRICE

/** Gratis-Rahmen, Rückfall bei unbekannter Wahl */
const val DefaultFrameId = "frame_line"

/** Gratis-Farbe, Rückfall bei unbekannter Wahl */
const val DefaultColorId = "color_cyan"

/** Gratis-Hintergrund, Rückfall bei unbekannter Wahl */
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
    // Rahmenfarben: Farbtöne stehen in global/ui/CardPaint.kt (gleiche IDs). Einfarbig günstig, Verläufe teurer, Regenbogen zuletzt.
    ShopItem(DefaultColorId, "Cyan", 0, ShopCategory.Color, "Standard"),
    ShopItem("color_white", "Weiß", 30, ShopCategory.Color),
    ShopItem("color_violet", "Violett", 30, ShopCategory.Color),
    ShopItem("color_orange", "Orange", 30, ShopCategory.Color),
    ShopItem("color_green", "Grün", 30, ShopCategory.Color),
    ShopItem("color_red", "Rot", 30, ShopCategory.Color),
    ShopItem("grad_lagoon", "Lagune", 120, ShopCategory.Color, "Blau – Türkis – Grün"),
    ShopItem("grad_candy", "Bonbon", 120, ShopCategory.Color, "Hellblau – Pink"),
    ShopItem("grad_sunset", "Sonnenuntergang", 160, ShopCategory.Color, "Rot – Orange – Gelb"),
    ShopItem("grad_nebula", "Nebel", 160, ShopCategory.Color, "Violett – Magenta"),
    ShopItem("grad_spring", "Frühling", 160, ShopCategory.Color, "Grün – Gelb"),
    ShopItem("grad_chrome", "Chrom", 200, ShopCategory.Color, "Silber – Weiß"),
    ShopItem("grad_rainbow", "Regenbogen", 350, ShopCategory.Color, "Alle Farben, läuft mit dem Glanz"),
    // Hintergründe für Heute und Karte: gezeichnet in global/ui/Backdrop.kt (gleiche IDs). Sehr gedimmt, rieseln langsam.
    ShopItem(DefaultBackgroundId, "Schlicht", 0, ShopCategory.Background, "Ruhiger Verlauf von oben"),
    ShopItem("bg_rain", "Regen", 60, ShopCategory.Background, "Feine Linien fallen langsam"),
    ShopItem("bg_particles", "Partikel", 100, ShopCategory.Background, "Lichtpunkte sinken und funkeln"),
    ShopItem("bg_grid", "Raster", 150, ShopCategory.Background, "Punktraster, ein heller Streifen wandert"),
    ShopItem("bg_aurora", "Aurora", 250, ShopCategory.Background, "Weiche Lichtbänder ziehen vorbei"),
    // Effekte auf der Karte (gezeichnet in global/ui/effects, IDs = LockEffect.id): immer kaufbar, gelten 3 Tage.
    ShopItem("fx_frost", "Frost", EFFECT_RENT_PRICE, ShopCategory.Effect, "Eiskristalle an den Rändern"),
    ShopItem("fx_flames", "Wellen", EFFECT_RENT_PRICE, ShopCategory.Effect, "Weiche Wellen rund um den Rand"),
    ShopItem("fx_lightning", "Blitze", EFFECT_RENT_PRICE, ShopCategory.Effect, "Zuckende Blitze ziehen um den Rand"),
    ShopItem("fx_glitch", "Glitch", EFFECT_RENT_PRICE, ShopCategory.Effect, "Kurze Bildstörungen am Rand"),
    ShopItem("fx_fire", "Flammen", EFFECT_RENT_PRICE, ShopCategory.Effect, "Lodernder Flammenrand rundherum"),
)

/** Aus dem Shop entfernte Artikel mit ihrem Kaufpreis: wer sie besitzt, bekommt die Punkte zurück. */
val RetiredItems: Map<String, Int> = mapOf("frame_bracket" to 80)

/** Alle Rahmen in Shop-Reihenfolge */
val Frames: List<ShopItem> = ShopItems.filter { it.category == ShopCategory.Frame }

/** Alle Rahmenfarben */
val CardColors: List<ShopItem> = ShopItems.filter { it.category == ShopCategory.Color }

/** Alle Hintergründe */
val Backgrounds: List<ShopItem> = ShopItems.filter { it.category == ShopCategory.Background }

/**
 * Kategorien im Shop.
 *
 * @property title Titel
 */
enum class ShopCategory(val title: String) { Frame("Kartenrahmen"), Color("Rahmenfarben"), Background("Hintergründe"), Effect("Sperrbildschirm-Effekte") }

/**
 * Artikel im Shop. Die [id] nie ändern (gespeichert). Preis 0 = gratis, gilt immer als gekauft.
 *
 * @property id eindeutige ID
 * @property name Name
 * @property price Preis in Cent
 * @property category Kategorie
 * @property hint kurzer Hinweistext
 */
data class ShopItem(val id: String, val name: String, val price: Int, val category: ShopCategory, val hint: String? = null)

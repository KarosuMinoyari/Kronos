package de.oscar.tagesplan.data

import android.content.Context
import de.oscar.tagesplan.logic.ShopState

enum class ShopCategory(val title: String) { Frame("Kartenrahmen") }

/** Artikel im Shop. Die [id] nie ändern (gespeichert). Preis 0 = gratis, gilt immer als gekauft. */
data class ShopItem(val id: String, val name: String, val price: Int, val category: ShopCategory, val hint: String? = null)

const val DefaultFrameId = "frame_line"

/** Alle Artikel. Erweitern: Zeile hinzufügen (neue Kategorie in [ShopCategory]). Rahmen nach Stufe sortiert. */
val ShopItems: List<ShopItem> = listOf(
    ShopItem(DefaultFrameId, "Linie", 0, ShopCategory.Frame, "Schlichte Haarlinie"),
    ShopItem("frame_bevel", "Fase", 40, ShopCategory.Frame, "Abgeschrägte Ecken"),
    ShopItem("frame_bracket", "Winkel", 80, ShopCategory.Frame, "Kräftige Eckwinkel"),
    ShopItem("frame_double", "Doppel", 150, ShopCategory.Frame, "Doppelte Linie, leuchtet"),
    ShopItem("frame_segment", "Segment", 250, ShopCategory.Frame, "Segmentierte Kontur, pulsiert"),
    ShopItem("frame_prism", "Prisma", 400, ShopCategory.Frame, "Umlaufender Glanz"),
)

val Frames: List<ShopItem> = ShopItems.filter { it.category == ShopCategory.Frame }

/** Gekaufte Artikel, gewählter Rahmen und Bewegungs-Schalter, lokal gespeichert. */
class ShopStore(context: Context) {
    private val prefs = context.getSharedPreferences("shop", Context.MODE_PRIVATE)

    fun load() = ShopState(
        owned = prefs.getStringSet("owned", null).orEmpty().toSet(),
        frame = prefs.getString("frame", null) ?: DefaultFrameId,
        motion = prefs.getBoolean("motion", true),
    )

    fun save(state: ShopState) {
        prefs.edit()
            .putStringSet("owned", state.owned)
            .putString("frame", state.frame)
            .putBoolean("motion", state.motion)
            .apply()
    }
}

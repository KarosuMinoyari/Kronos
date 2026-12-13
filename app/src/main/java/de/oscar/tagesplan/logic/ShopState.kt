package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.DefaultFrameId
import de.oscar.tagesplan.data.Frames
import de.oscar.tagesplan.data.ShopCategory
import de.oscar.tagesplan.data.ShopItem

/** Gekaufte Artikel-IDs, gewählter Kartenrahmen, ob höhere Rahmen sich bewegen dürfen. */
data class ShopState(
    val owned: Set<String> = emptySet(),
    val frame: String = DefaultFrameId,
    val motion: Boolean = true,
) {
    fun owns(item: ShopItem) = item.price == 0 || item.id in owned

    /** Kauf zieht den Preis ab. null, wenn schon gekauft oder zu wenig Punkte. */
    fun buy(item: ShopItem, quests: QuestState): Pair<ShopState, QuestState>? =
        if (owns(item) || quests.points < item.price) null
        else copy(owned = owned + item.id) to quests.copy(points = quests.points - item.price)

    /** Nur gekaufte Rahmen lassen sich wählen; sonst bleibt alles, wie es ist. */
    fun select(item: ShopItem): ShopState =
        if (item.category == ShopCategory.Frame && owns(item)) copy(frame = item.id) else this

    /** Gewählter Rahmen; unbekannte oder nicht (mehr) gekaufte IDs fallen auf den Gratis-Rahmen zurück. */
    val frameItem: ShopItem
        get() = Frames.firstOrNull { it.id == frame && owns(it) } ?: Frames.first { it.id == DefaultFrameId }
}

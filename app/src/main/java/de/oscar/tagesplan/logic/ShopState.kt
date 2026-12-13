package de.oscar.tagesplan.logic

import de.oscar.tagesplan.data.Backgrounds
import de.oscar.tagesplan.data.CardColors
import de.oscar.tagesplan.data.DefaultBackgroundId
import de.oscar.tagesplan.data.DefaultColorId
import de.oscar.tagesplan.data.DefaultFrameId
import de.oscar.tagesplan.data.Frames
import de.oscar.tagesplan.data.RetiredItems
import de.oscar.tagesplan.data.ShopCategory
import de.oscar.tagesplan.data.ShopItem

/** Wählbare Bildraten der Rahmen-Animation: Sparsam, Flüssig (Standard), Sehr flüssig. */
val FpsChoices = listOf(15, 30, 60)
const val DefaultFps = 30

/** Gekaufte Artikel-IDs, gewählter Kartenrahmen und Rahmenfarbe, ob höhere Rahmen sich bewegen dürfen und wie flüssig. */
data class ShopState(
    val owned: Set<String> = emptySet(),
    val frame: String = DefaultFrameId,
    val color: String = DefaultColorId,
    val background: String = DefaultBackgroundId,
    /** Hintergrund auf Heute und Karte überhaupt zeigen. */
    val backgroundOn: Boolean = true,
    val motion: Boolean = true,
    val fps: Int = DefaultFps,
) {
    fun owns(item: ShopItem) = item.price == 0 || item.id in owned

    /** Kauf zieht den Preis ab. null, wenn schon gekauft oder zu wenig Punkte. */
    fun buy(item: ShopItem, quests: QuestState): Pair<ShopState, QuestState>? =
        if (owns(item) || quests.points < item.price) null
        else copy(owned = owned + item.id) to quests.copy(points = quests.points - item.price)

    /** Nur Gekauftes lässt sich wählen (Rahmen oder Farbe); sonst bleibt alles, wie es ist. */
    fun select(item: ShopItem): ShopState = when {
        !owns(item) -> this
        item.category == ShopCategory.Frame -> copy(frame = item.id)
        item.category == ShopCategory.Color -> copy(color = item.id)
        item.category == ShopCategory.Background -> copy(background = item.id)
        else -> this
    }

    /** Entfernte Artikel ([RetiredItems]) erstatten und austragen; Auswahl eines nicht mehr vorhandenen Rahmens zurück auf Gratis. */
    fun withoutRetired(quests: QuestState): Pair<ShopState, QuestState> {
        val gone = owned.filter { it in RetiredItems }
        val refund = gone.sumOf { RetiredItems.getValue(it) }
        val keptFrame = if (Frames.any { it.id == frame }) frame else DefaultFrameId
        return copy(owned = owned - gone.toSet(), frame = keptFrame) to quests.copy(points = quests.points + refund)
    }

    /** Gewählter Rahmen; unbekannte oder nicht (mehr) gekaufte IDs fallen auf den Gratis-Rahmen zurück. */
    val frameItem: ShopItem
        get() = Frames.firstOrNull { it.id == frame && owns(it) } ?: Frames.first { it.id == DefaultFrameId }

    /** Gewählter Hintergrund; unbekannte oder nicht gekaufte IDs fallen auf den Gratis-Hintergrund zurück. */
    val backgroundItem: ShopItem
        get() = Backgrounds.firstOrNull { it.id == background && owns(it) } ?: Backgrounds.first { it.id == DefaultBackgroundId }

    /** Gewählte Rahmenfarbe; unbekannte oder nicht gekaufte IDs fallen auf die Standardfarbe zurück. */
    val colorItem: ShopItem
        get() = CardColors.firstOrNull { it.id == color && owns(it) } ?: CardColors.first { it.id == DefaultColorId }
}

/** Nur erlaubte Bildraten; alles andere (alter oder kaputter Speicherstand) wird zu [DefaultFps]. */
fun validFps(fps: Int): Int = if (fps in FpsChoices) fps else DefaultFps

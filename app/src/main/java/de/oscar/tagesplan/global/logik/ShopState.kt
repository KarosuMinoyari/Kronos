/*
 * Kauf- und Auswahlregeln im Shop.
 */
package de.oscar.tagesplan.global.logik

import de.oscar.tagesplan.global.daten.Backgrounds
import de.oscar.tagesplan.global.daten.CardColors
import de.oscar.tagesplan.global.daten.DefaultBackgroundId
import de.oscar.tagesplan.global.daten.DefaultColorId
import de.oscar.tagesplan.global.daten.DefaultFrameId
import de.oscar.tagesplan.global.daten.Frames
import de.oscar.tagesplan.global.daten.RetiredItems
import de.oscar.tagesplan.global.daten.ShopCategory
import de.oscar.tagesplan.global.daten.ShopItem
import de.oscar.tagesplan.global.logik.FrameLevels.FRAME_MAX_LEVEL
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_AUTO
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_MAX_LEVEL
import de.oscar.tagesplan.global.logik.LockEffects.activeEffect
import de.oscar.tagesplan.global.logik.LockEffects.rentActive
import de.oscar.tagesplan.global.logik.LockEffects.rentUntilAfterPurchase
import de.oscar.tagesplan.global.logik.LockEffects.upgradePrice
import de.oscar.tagesplan.global.logik.ShopOptions.DefaultFps
import java.time.LocalDate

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
    /** Sperrbildschirm-Effekte: gekauft bis (ausschließlich) Datum, gewählter Effekt, Upgrade-Stufe je Effekt. */
    val effectUntil: Map<String, LocalDate> = emptyMap(),
    val effectChoice: String = EFFECT_AUTO,
    val effectLevel: Map<String, Int> = emptyMap(),
    /** Stufe je Kartenrahmen (1..3), dauerhaft. */
    val frameLevel: Map<String, Int> = emptyMap(),
) {
    /** Effekte gehören nie dauerhaft: sie werden für [EFFECT_RENT_DAYS] Tage gekauft und lassen sich immer wieder kaufen. */
    fun owns(item: ShopItem) = item.category != ShopCategory.Effect && (item.price == 0 || item.id in owned)

    /**
     * Kauf zieht den Preis ab. null, wenn schon gekauft oder zu wenig Punkte.
     * Effekte: gelten ab heute [EFFECT_RENT_DAYS] Tage (läuft noch einer, wird verlängert) und werden gleich gewählt.
     */
    fun buy(item: ShopItem, quests: QuestState, today: LocalDate = LocalDate.now()): Pair<ShopState, QuestState>? = when {
        owns(item) || quests.points < item.price -> null
        item.category == ShopCategory.Effect ->
            copy(effectUntil = effectUntil + (item.id to rentUntilAfterPurchase(effectUntil[item.id], today)), effectChoice = item.id) to
                quests.copy(points = quests.points - item.price)
        else -> copy(owned = owned + item.id) to quests.copy(points = quests.points - item.price)
    }

    fun effectLevelOf(effect: LockEffect) = (effectLevel[effect.id] ?: 1).coerceIn(1, EFFECT_MAX_LEVEL)

    /** Upgrade auf die nächste Stufe (bleibt dauerhaft). Nur für einen heute gekauften (laufenden) Effekt und mit genug Punkten, sonst null. */
    fun upgrade(effect: LockEffect, quests: QuestState, today: LocalDate): Pair<ShopState, QuestState>? {
        val price = upgradePrice(effectLevelOf(effect)) ?: return null
        if (!rentActive(effectUntil[effect.id], today) || quests.points < price) return null
        return copy(effectLevel = effectLevel + (effect.id to effectLevelOf(effect) + 1)) to quests.copy(points = quests.points - price)
    }

    fun frameLevelOf(frameId: String) = (frameLevel[frameId] ?: 1).coerceIn(1, FRAME_MAX_LEVEL)

    /** Upgrade eines gekauften Rahmens auf die nächste Stufe (gleiche Preise wie bei den Effekten), sonst null. */
    fun upgradeFrame(item: ShopItem, quests: QuestState): Pair<ShopState, QuestState>? {
        val level = frameLevelOf(item.id)
        val price = upgradePrice(level) ?: return null
        if (item.category != ShopCategory.Frame || !owns(item) || quests.points < price) return null
        return copy(frameLevel = frameLevel + (item.id to level + 1)) to quests.copy(points = quests.points - price)
    }

    /** Effekt, der heute auf der Karte läuft, oder null. */
    fun activeEffect(today: LocalDate): LockEffect? = activeEffect(effectChoice, effectUntil, today)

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

/** Kauf- und Auswahlregeln im Shop. */
object ShopOptions {
    /** Wählbare Bildraten der Rahmen-Animation: Sparsam, Flüssig (Standard), Sehr flüssig. */
    val FpsChoices = listOf(15, 30, 60)

    const val DefaultFps = 30

    /** Nur erlaubte Bildraten; alles andere (alter oder kaputter Speicherstand) wird zu [DefaultFps]. */
    fun validFps(fps: Int): Int = if (fps in FpsChoices) fps else DefaultFps
}

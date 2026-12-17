/*
 * Einstellungen der Sperrbildschirm-Effekte.
 */
package de.oscar.tagesplan.einstellungen.ui

import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.LockEffect
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_AUTO
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_OFF
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_RENT_DAYS
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_RENT_PRICE
import de.oscar.tagesplan.global.logik.LockEffects.effectLevelLabel
import de.oscar.tagesplan.global.logik.LockEffects.rentActive
import de.oscar.tagesplan.global.logik.LockEffects.rentDaysLeft
import de.oscar.tagesplan.global.logik.LockEffects.upgradePrice
import de.oscar.tagesplan.global.logik.ShopState
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDate

/**
 * Wahl des Effekts (Automatisch, Aus oder ein gekaufter), je Effekt Restlaufzeit und Stufe mit Schichtzahl, dazu
 * Upgrade auf eine stärkere Stufe gegen Punkte. Seit 1.31.0 gibt es Effekte nur im Shop (keine Streak-Freischaltung).
 *
 * @param shop Käufe und Auswahl aus dem Shop
 * @param points Punkte
 * @param onShopChange wird mit dem geänderten Shop-Stand aufgerufen
 * @param onUpgrade wird zum Aufwerten aufgerufen
 * @param shopOn false = keine Käufe und Upgrades anbieten
 */
@Composable
internal fun EffectSettings(shop: ShopState, points: Int, onShopChange: (ShopState) -> Unit, onUpgrade: (LockEffect) -> Unit, shopOn: Boolean) {
    val today = LocalDate.now()
    val active = shop.activeEffect(today)
    Text(
        if (shopOn) "Effekte gibt es im Shop: $EFFECT_RENT_PRICE P für $EFFECT_RENT_DAYS Tage. Stärkere Stufen bleiben dauerhaft."
        else "Der Shop ist ausgeschaltet. Gekaufte Effekte laufen bis zum Ablauf weiter.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp),
    )
    SettingRow(
        label = "Automatisch",
        hint = "Zuletzt gekaufter laufender Effekt" + (active?.takeIf { shop.effectChoice == EFFECT_AUTO }?.let { ": ${it.title}" } ?: ""),
        value = if (shop.effectChoice == EFFECT_AUTO) "AN" else "",
        valueColor = BlockColors.Green,
        modifier = Modifier.selectable(shop.effectChoice == EFFECT_AUTO, role = Role.RadioButton) { onShopChange(shop.copy(effectChoice = EFFECT_AUTO)) },
    )
    SettingRow(
        label = "Aus",
        hint = "Kein Effekt auf der Karte",
        value = if (shop.effectChoice == EFFECT_OFF) "AN" else "",
        valueColor = BlockColors.Green,
        modifier = Modifier.selectable(shop.effectChoice == EFFECT_OFF, role = Role.RadioButton) { onShopChange(shop.copy(effectChoice = EFFECT_OFF)) },
    )
    LockEffect.entries.forEach { effect ->
        val until = shop.effectUntil[effect.id]
        val available = rentActive(until, today)
        val days = rentDaysLeft(until, today)
        val level = shop.effectLevelOf(effect)
        val chosen = shop.effectChoice == effect.id
        val source = listOfNotNull(
            if (days > 0) "gekauft: noch $days ${if (days == 1L) "Tag" else "Tage"}" else if (shopOn) "im Shop kaufbar" else "nicht gekauft",
            effectLevelLabel(effect, level),
        ).joinToString(" · ")
        SettingRow(
            label = effect.title,
            hint = source,
            value = when {
                chosen && available -> "AN"
                chosen -> "ABGELAUFEN"
                available -> "WÄHLEN"
                else -> "NICHT GEKAUFT"
            },
            valueColor = when {
                chosen && available -> BlockColors.Green
                chosen -> BlockColors.Red
                available -> Ink.Secondary
                else -> Ink.Tertiary
            },
            modifier = Modifier.selectable(chosen, enabled = available, role = Role.RadioButton) { onShopChange(shop.copy(effectChoice = effect.id)) },
        )
        val price = upgradePrice(level)
        if (available && price != null && shopOn) {
            TextAction("Stärker machen: ${effectLevelLabel(effect, level + 1)} für $price P", if (points >= price) Ink.Primary else Ink.Tertiary) {
                if (points >= price) onUpgrade(effect)
            }
        }
    }
}

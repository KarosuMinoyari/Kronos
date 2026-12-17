/*
 * Einstellungen Grafik: Rahmen, Farben, Hintergrund, Übergänge.
 */
package de.oscar.tagesplan.einstellungen.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.Backgrounds
import de.oscar.tagesplan.global.daten.CardColors
import de.oscar.tagesplan.global.daten.Frames
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.ShopItem
import de.oscar.tagesplan.global.daten.ViewStore
import de.oscar.tagesplan.global.logik.Backdrops.BG_MAX_LEVEL
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLayers
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevel
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevelStreak
import de.oscar.tagesplan.global.logik.FrameLevels.frameLevelLabel
import de.oscar.tagesplan.global.logik.LockEffects.layerLabel
import de.oscar.tagesplan.global.logik.LockEffects.upgradePrice
import de.oscar.tagesplan.global.logik.ShopOptions.FpsChoices
import de.oscar.tagesplan.global.logik.ShopState
import de.oscar.tagesplan.global.logik.SwapStyle
import de.oscar.tagesplan.global.ui.CardPaint
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.cardPaint
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.shop.ui.FramePreview

private val FpsLabels = mapOf(15 to "Sparsam", 30 to "Flüssig", 60 to "Sehr flüssig")

/**
 * Live-Vorschau, gekaufte Rahmen, gekaufte Rahmenfarben und Schalter für die Bewegung.
 *
 * @param shop Käufe und Auswahl aus dem Shop
 * @param active true, solange der Bildschirm sichtbar ist
 * @param streak aktueller Streak in Tagen
 * @param onShopChange wird mit dem geänderten Shop-Stand aufgerufen
 * @param onPreview wird für die Vollbild-Vorschau aufgerufen
 * @param points Punkte
 * @param onUpgradeFrame wird zum Aufwerten eines Rahmens aufgerufen
 * @param shopOn false = keine Käufe und Upgrades anbieten
 */
@Composable
internal fun CardDesignSection(shop: ShopState, active: Boolean, streak: Int, onShopChange: (ShopState) -> Unit, onPreview: (ShopItem) -> Unit, points: Int, onUpgradeFrame: (ShopItem) -> Unit, shopOn: Boolean) {
    val frame = shop.frameItem
    val color = shop.colorItem
    val paint = cardPaint(color.id)

    // Live: zeigt genau die aktuelle Kombination, bewegt sich wie auf der Karte (wenn Bewegung an).
    Row(Modifier.fillMaxWidth().padding(vertical = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        FramePreview(frame.id, paint, motion = active && shop.motion, fps = shop.fps, width = 76.dp, height = 112.dp, frameLevel = shop.frameLevelOf(frame.id))
        Spacer(Modifier.width(22.dp))
        Column(Modifier.weight(1f)) {
            Label("Auf der Karte")
            Spacer(Modifier.height(6.dp))
            Text(frame.name, style = Type.RowTitle, color = Ink.Primary)
            Text(frameLevelLabel(shop.frameLevelOf(frame.id)), style = Type.RowHint, color = Ink.Tertiary)
            Text(color.name, style = Type.RowHint, color = paint.accent)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))

    Spacer(Modifier.height(18.dp))
    Label("Rahmen")
    Frames.filter(shop::owns).forEach { item ->
        val isSelected = item == frame
        Column(Modifier.selectable(isSelected, role = Role.RadioButton) { onShopChange(shop.select(item)) }) {
            Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                Box(Modifier.clickable(onClickLabel = "Stufen ansehen") { onPreview(item) }) {
                    FramePreview(item.id, if (isSelected) paint else CardPaint(listOf(Ink.Tertiary)), frameLevel = shop.frameLevelOf(item.id))
                }
                Spacer(Modifier.width(18.dp))
                Column(Modifier.weight(1f)) {
                    Text(item.name, style = Type.RowTitle, color = if (isSelected) Ink.Primary else Ink.Secondary)
                    Text(frameLevelLabel(shop.frameLevelOf(item.id)), style = Type.RowHint, color = Ink.Tertiary)
                    item.hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
                }
                if (isSelected) Label("Aktiv", color = paint.accent)
            }
            upgradePrice(shop.frameLevelOf(item.id))?.takeIf { shopOn }?.let { price ->
                TextAction("Stärker machen: ${frameLevelLabel(shop.frameLevelOf(item.id) + 1)} für $price P", if (points >= price) Ink.Primary else Ink.Tertiary) {
                    if (points >= price) onUpgradeFrame(item)
                }
            }
            Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
        }
    }

    Spacer(Modifier.height(22.dp))
    Label("Farbe")
    Spacer(Modifier.height(12.dp))
    // Farbfelder: senkrechter Verlauf bzw. Vollfarbe, gewähltes Feld mit heller Kontur.
    FlowRow(horizontalArrangement = Arrangement.spacedBy(10.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
        CardColors.filter(shop::owns).forEach { item ->
            val isSelected = item == color
            Box(
                Modifier
                    .size(44.dp)
                    .semantics { contentDescription = item.name }
                    .selectable(isSelected, role = Role.RadioButton) { onShopChange(shop.select(item)) }
                    .then(if (isSelected) Modifier.border(1.5.dp, Ink.Primary, RoundedCornerShape(4.dp)) else Modifier)
                    .padding(5.dp)
                    .background(cardPaint(item.id).vertical, RoundedCornerShape(2.dp)),
            )
        }
    }
    Spacer(Modifier.height(14.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))

    SettingRow(
        label = "Bewegung",
        hint = "Pulsieren und Glanz der höheren Rahmen, nur solange die Karte sichtbar ist. Aus spart Akku.",
        value = if (shop.motion) "AN" else "AUS",
        valueColor = if (shop.motion) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(shop.motion, role = Role.Switch) { onShopChange(shop.copy(motion = it)) },
    )
    FpsPicker(shop.fps, enabled = shop.motion, accent = paint.accent) { onShopChange(shop.copy(fps = it)) }

    Spacer(Modifier.height(22.dp))
    SettingRow(
        label = "Hintergrund",
        hint = "Sehr gedimmt hinter Heute und der Karte. Bewegt sich nur mit „Bewegung“ und nur, solange sichtbar.",
        value = if (shop.backgroundOn) "AN" else "AUS",
        valueColor = if (shop.backgroundOn) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(shop.backgroundOn, role = Role.Switch) { onShopChange(shop.copy(backgroundOn = it)) },
    )
    if (shop.backgroundOn) {
        val chosen = shop.backgroundItem
        val bgLevel = backgroundLevel(streak)
        Text(
            "Streak: $streak ${if (streak == 1) "Tag" else "Tage"} · Hintergründe auf " + layerLabel(bgLevel, backgroundLayers(bgLevel)) +
                (if (bgLevel < BG_MAX_LEVEL) " · Stufe ${bgLevel + 1} ab ${backgroundLevelStreak(bgLevel + 1)} Tagen Streak" else "") +
                ". Reißt die Streak ab, gilt wieder Stufe 1; der Schonfall hält die Stufe. Vorschaubild antippen: alle Stufen ansehen.",
            style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp),
        )
        Backgrounds.filter(shop::owns).forEach { item ->
            val isSelected = item == chosen
            Column(Modifier.selectable(isSelected, role = Role.RadioButton) { onShopChange(shop.select(item)) }) {
                Row(Modifier.fillMaxWidth().padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
                    Box(Modifier.clickable(onClickLabel = "Stufen ansehen") { onPreview(item) }) {
                        FramePreview(frame.id, paint, backgroundId = item.id, backgroundLevel = bgLevel, motion = isSelected && active && shop.motion, fps = shop.fps)
                    }
                    Spacer(Modifier.width(18.dp))
                    Column(Modifier.weight(1f)) {
                        Text(item.name, style = Type.RowTitle, color = if (isSelected) Ink.Primary else Ink.Secondary)
                        item.hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
                    }
                    if (isSelected) Label("Aktiv", color = paint.accent)
                }
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
            }
        }
    }
    if (shopOn && (Frames + CardColors + Backgrounds).any { !shop.owns(it) }) {
        Spacer(Modifier.height(12.dp))
        Text("Weitere Rahmen, Farben und Hintergründe gibt es im Shop.", style = Type.RowHint, color = Ink.Tertiary)
    }
}

/**
 * Übergang beim Blockwechsel: Zufall (Standard) oder ein fester Stil; darunter pro Phase (Blockname) ein eigener Stil,
 * Antippen wechselt reihum (wie oben → Überblenden → … → wie oben). Gilt für Heute und die Karte, nur mit „Bewegung“.
 *
 * @param plan Blöcke des Tagesplans
 */
@Composable
internal fun SwapSettings(plan: List<PlanBlock>) {
    val context = LocalContext.current
    val view = remember { ViewStore(context) }
    var fixed by remember { mutableStateOf(view.swapFixed) }
    var perPhase by remember { mutableStateOf(view.swapPerPhase) }
    Text(
        "Wenn ein Block endet, wechselt die Anzeige mit einem kurzen Übergang (gut eine halbe Sekunde). Nur mit „Bewegung“.",
        style = Type.RowHint,
        color = Ink.Tertiary,
        modifier = Modifier.padding(vertical = 12.dp),
    )
    val options: List<SwapStyle?> = listOf(null) + SwapStyle.entries
    FlowRow(horizontalArrangement = Arrangement.spacedBy(18.dp), verticalArrangement = Arrangement.spacedBy(4.dp)) {
        options.forEach { o ->
            val on = o == fixed
            Column(Modifier.heightIn(min = 44.dp).selectable(on, role = Role.RadioButton) { fixed = o; view.swapFixed = o }, verticalArrangement = Arrangement.Center) {
                Label(o?.label ?: "Zufall", color = if (on) Ink.Primary else Ink.Secondary)
                Spacer(Modifier.height(4.dp))
                Box(Modifier.width(18.dp).height(2.dp).background(if (on) Ink.Primary else Color.Transparent))
            }
        }
    }
    Spacer(Modifier.height(18.dp))
    Label("Pro Phase")
    Spacer(Modifier.height(4.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    plan.sortedBy { it.start }.map { it.title }.distinct().forEach { title ->
        val own = perPhase[title]
        SettingRow(
            label = title,
            value = (own?.label ?: "wie oben").uppercase(),
            valueColor = if (own != null) Ink.Primary else Ink.Tertiary,
            modifier = Modifier.clickable {
                // Reihum: wie oben → jeder Stil → wie oben.
                val next = options.getOrNull(options.indexOf(own) + 1)
                perPhase = if (next == null) perPhase - title else perPhase + (title to next)
                view.swapPerPhase = perPhase
            },
        )
    }
}

/**
 * Flüssigkeit der Rahmen-Animation: drei Felder nebeneinander, gewähltes mit Strich in der Rahmenfarbe.
 *
 * @param fps Bilder pro Sekunde
 * @param enabled true = eingeschaltet bzw. bedienbar
 * @param accent Akzentfarbe
 * @param onChange wird mit dem neuen Wert aufgerufen
 */
@Composable
private fun FpsPicker(fps: Int, enabled: Boolean, accent: Color, onChange: (Int) -> Unit) {
    Column(Modifier.padding(top = 14.dp)) {
        Text("Flüssigkeit", style = Type.RowTitle, color = if (enabled) Ink.Primary else Ink.Tertiary)
        Text("Bilder pro Sekunde der bewegten Rahmen. Sparsam schont den Akku.", style = Type.RowHint, color = Ink.Tertiary)
        Spacer(Modifier.height(12.dp))
        Row(Modifier.fillMaxWidth().border(1.dp, Ink.Hairline)) {
            FpsChoices.forEach { choice ->
                val selected = choice == fps
                Column(
                    Modifier
                        .weight(1f)
                        .heightIn(min = 56.dp)
                        .selectable(selected, enabled = enabled, role = Role.RadioButton) { onChange(choice) }
                        .background(if (selected) Ink.Surface else Ink.Background)
                        .padding(vertical = 10.dp),
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    val on = selected && enabled
                    Text("$choice", style = Type.Clock, color = if (on) accent else Ink.Tertiary)
                    Spacer(Modifier.height(4.dp))
                    Label(FpsLabels.getValue(choice), color = if (on) Ink.Primary else Ink.Tertiary)
                    Spacer(Modifier.height(6.dp))
                    Box(Modifier.width(18.dp).height(2.dp).background(if (on) accent else Color.Transparent))
                }
            }
        }
        Spacer(Modifier.height(14.dp))
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

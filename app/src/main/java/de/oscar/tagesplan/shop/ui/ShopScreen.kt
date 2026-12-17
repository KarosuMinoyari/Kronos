/*
 * Tab Shop.
 */
package de.oscar.tagesplan.shop.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.combinedClickable
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clipToBounds
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.daten.ShopCategory
import de.oscar.tagesplan.global.daten.ShopItem
import de.oscar.tagesplan.global.daten.ShopItems
import de.oscar.tagesplan.global.logik.Backdrops.BG_MAX_LEVEL
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLayers
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevel
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevelStreak
import de.oscar.tagesplan.global.logik.FrameLevels.frameLevelLabel
import de.oscar.tagesplan.global.logik.LockEffect
import de.oscar.tagesplan.global.logik.LockEffects.EFFECT_RENT_DAYS
import de.oscar.tagesplan.global.logik.LockEffects.effectLevelLabel
import de.oscar.tagesplan.global.logik.LockEffects.layerLabel
import de.oscar.tagesplan.global.logik.LockEffects.rentDaysLeft
import de.oscar.tagesplan.global.logik.ShopOptions.DefaultFps
import de.oscar.tagesplan.global.logik.ShopState
import de.oscar.tagesplan.global.ui.CardPaint
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.backdrop
import de.oscar.tagesplan.global.ui.cardFrame
import de.oscar.tagesplan.global.ui.cardPaint
import de.oscar.tagesplan.global.ui.effects.lockEffect
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import java.time.LocalDate

/**
 * Shop: Punkte gegen Artikel tauschen, nach Kategorie gruppiert. Kauf mit zweitem Tipp bestätigt.
 *
 * @param points Punkte
 * @param shop Käufe und Auswahl aus dem Shop
 * @param streak aktueller Streak in Tagen
 * @param onPreview wird für die Vollbild-Vorschau aufgerufen
 * @param onBuy wird beim Kauf aufgerufen
 */
@Composable
fun ShopScreen(points: Int, shop: ShopState, streak: Int, onPreview: (ShopItem) -> Unit, onBuy: (ShopItem) -> Unit) {
    val bgLevel = backgroundLevel(streak)
    val myPaint = cardPaint(shop.colorItem.id)
    val myFrame = shop.frameItem.id
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 32.dp)) {
        item { Text("Punkte aus Quests hier eintauschen. Dein Guthaben steht oben rechts.", style = Type.Hint, color = Ink.Tertiary) }
        ShopCategory.entries.forEach { category ->
            val items = ShopItems.filter { it.category == category }
            item(key = category.name) {
                Spacer(Modifier.height(40.dp))
                Row {
                    Label(category.title)
                    Spacer(Modifier.weight(1f))
                    if (category == ShopCategory.Effect) Label("$EFFECT_RENT_DAYS Tage") else Label("${items.count(shop::owns)}/${items.size}")
                }
                Spacer(Modifier.height(4.dp))
                val hint = when (category) {
                    ShopCategory.Frame -> "Lange drücken: Vorschau auf der Karte, Wischen zeigt Stufe 1 bis 3. Upgrades unter Optionen → Grafik."
                    ShopCategory.Color -> "Lange drücken: Karte mit deinem Rahmen in dieser Farbe."
                    ShopCategory.Background -> "Kauf bleibt dauerhaft. Die Stufe folgt deiner Streak: " +
                        (2..BG_MAX_LEVEL).joinToString(", ") { "Stufe $it ab ${backgroundLevelStreak(it)} Tagen" } + ". Lange drücken: Karte mit diesem Hintergrund, Wischen zeigt alle Stufen."
                    ShopCategory.Effect -> "Kauf gilt $EFFECT_RENT_DAYS Tage und wird gleich aktiv; nochmal kaufen verlängert. Stärkere Stufen gegen Punkte unter Optionen → Grafik. Lange drücken: Vorschau."
                }
                Text(hint, style = Type.RowHint, color = Ink.Tertiary)
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
            }
            items(items, key = { it.id }) { item ->
                val owned = shop.owns(item)
                // Rahmen: in deiner Farbe (ungekauft grau). Farben: dein Rahmen in dieser Farbe.
                val (frame, paint, kicker) = when (category) {
                    ShopCategory.Frame -> Triple(item.id, if (owned) myPaint else CardPaint(listOf(Ink.Secondary)), frameLevelLabel(shop.frameLevelOf(item.id)))
                    ShopCategory.Color -> cardPaint(item.id).let { Triple(myFrame, it, if (it.isGradient) "Verlauf" else "Einfarbig") }
                    ShopCategory.Background -> Triple(myFrame, myPaint, layerLabel(bgLevel, backgroundLayers(bgLevel)))
                    ShopCategory.Effect -> Triple(myFrame, myPaint, LockEffect.of(item.id)?.let { effectLevelLabel(it, shop.effectLevelOf(it)) } ?: "Effekt")
                }
                val background = item.id.takeIf { category == ShopCategory.Background }
                val daysLeft = rentDaysLeft(shop.effectUntil[item.id], LocalDate.now())
                val status = when {
                    category == ShopCategory.Effect && daysLeft > 0 -> "Gekauft: noch $daysLeft ${if (daysLeft == 1L) "Tag" else "Tage"}"
                    category == ShopCategory.Background && bgLevel < BG_MAX_LEVEL -> (item.hint?.let { "$it · " } ?: "") + "Stufe ${bgLevel + 1} ab ${backgroundLevelStreak(bgLevel + 1)} Tagen Streak"
                    else -> null
                }
                ShopRow(item, kicker, frame, paint, background, owned, points, status, LockEffect.of(item.id), bgLevel, shop.frameLevelOf(frame), onPreview = { onPreview(item) }) { onBuy(item) }
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            Text("Gekaufte Rahmen, Farben und Hintergründe wählst du unter Optionen → Grafik, dort auch den Effekt und deine Streak.", style = Type.RowHint, color = Ink.Tertiary)
        }
    }
}

/**
 * Kleine Hochformat-Karte mit Rahmen und Farbe; in Listen statisch (Vorschau soll keinen Akku kosten).
 *
 * @param frameId Shop-ID des Kartenrahmens
 * @param paint Rahmenfarbe
 * @param motion true, wenn Bewegung erlaubt ist
 * @param fps Bilder pro Sekunde
 * @param width Breite
 * @param height Höhe
 * @param backgroundId Shop-ID des Hintergrunds, null = keiner
 * @param backgroundLevel Stufe des Hintergrunds
 * @param effect Sperrbildschirm-Effekt
 * @param frameLevel Stufe des Kartenrahmens
 */
@Composable
internal fun FramePreview(
    frameId: String,
    paint: CardPaint,
    motion: Boolean = false,
    fps: Int = DefaultFps,
    width: Dp = 38.dp,
    height: Dp = 56.dp,
    backgroundId: String? = null,
    backgroundLevel: Int = 1,
    effect: LockEffect? = null,
    frameLevel: Int = 1,
) {
    val scale = width / 38.dp * 0.35f
    Box(
        Modifier
            .size(width = width, height = height)
            .clipToBounds()
            .background(Ink.Surface)
            .backdrop(backgroundId, paint.accent, motion, fps, scale, backgroundLevel)
            .cardFrame(frameId, paint, motion, fps, scale = scale, level = frameLevel)
            .lockEffect(effect, 2, motion, fps, paint.accent, scale = width / 38.dp * 0.5f),
    )
}

/**
 * Zeile eines Shop-Artikels mit Vorschau und Kauf.
 *
 * @param item Artikel aus dem Shop
 * @param kicker kleine Zeile über dem Namen
 * @param previewFrame Rahmen der Vorschau
 * @param previewPaint Farbe der Vorschau
 * @param previewBackground Hintergrund der Vorschau
 * @param owned IDs der gekauften Artikel
 * @param points Punkte
 * @param status Statustext rechts
 * @param previewEffect Effekt der Vorschau, null = keiner
 * @param backgroundLevel Stufe des Hintergrunds
 * @param frameLevel Stufe des Kartenrahmens
 * @param onPreview wird für die Vollbild-Vorschau aufgerufen
 * @param onBuy wird beim Kauf aufgerufen
 */
@Composable
private fun ShopRow(
    item: ShopItem,
    kicker: String,
    previewFrame: String,
    previewPaint: CardPaint,
    previewBackground: String?,
    owned: Boolean,
    points: Int,
    status: String?,
    previewEffect: LockEffect?,
    backgroundLevel: Int,
    frameLevel: Int,
    onPreview: () -> Unit,
    onBuy: () -> Unit,
) {
    // Nach einem Kauf ändert sich owned bzw. die Restlaufzeit: Bestätigung zurücksetzen (kein Doppelkauf).
    var armed by remember(owned, status) { mutableStateOf(false) }
    val missing = item.price - points
    val note = when {
        owned || !armed -> status ?: item.hint
        missing > 0 -> "Noch $missing P sammeln."
        else -> "Für ${item.price} P kaufen? Nochmal tippen."
    }
    // Tippen: kaufen (mit Bestätigung). Lange drücken: Vollbild-Vorschau, auch für Gekauftes und Ungekauftes.
    Column(
        Modifier.combinedClickable(
            onLongClickLabel = "Vorschau",
            onLongClick = onPreview,
        ) { if (!owned) { if (armed && missing <= 0) onBuy() else armed = !armed } },
    ) {
        Row(Modifier.fillMaxWidth().heightIn(min = 88.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            FramePreview(previewFrame, previewPaint, backgroundId = previewBackground, backgroundLevel = backgroundLevel, effect = previewEffect, frameLevel = frameLevel)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Label(kicker)
                Spacer(Modifier.height(2.dp))
                Text(item.name, style = Type.RowTitle, color = Ink.Primary)
                note?.let { Text(it, style = Type.RowHint, color = if (armed && missing > 0) BlockColors.Red else Ink.Tertiary) }
            }
            Spacer(Modifier.width(12.dp))
            when {
                item.price == 0 -> Label("Gratis", color = Ink.Secondary)
                owned -> Label("Gekauft", color = BlockColors.Green)
                else -> Text("${item.price} P", style = Type.Clock, color = if (missing > 0) Ink.Tertiary else Ink.Primary)
            }
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

package de.oscar.tagesplan.ui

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
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.data.ShopCategory
import de.oscar.tagesplan.data.ShopItem
import de.oscar.tagesplan.data.ShopItems
import de.oscar.tagesplan.logic.ShopState
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type

/** Shop: Punkte gegen Artikel tauschen, nach Kategorie gruppiert. Kauf mit zweitem Tipp bestätigt. */
@Composable
fun ShopScreen(points: Int, shop: ShopState, accent: Color, onPreview: (ShopItem) -> Unit, onBuy: (ShopItem) -> Unit) {
    LazyColumn(Modifier.fillMaxSize(), contentPadding = PaddingValues(start = 28.dp, end = 28.dp, top = 24.dp, bottom = 32.dp)) {
        item { PointsHeader(points, "Punkte aus Quests hier eintauschen.") }
        ShopCategory.entries.forEach { category ->
            val items = ShopItems.filter { it.category == category }
            item(key = category.name) {
                Spacer(Modifier.height(40.dp))
                Row {
                    Label(category.title)
                    Spacer(Modifier.weight(1f))
                    Label("${items.count(shop::owns)}/${items.size}")
                }
                Spacer(Modifier.height(4.dp))
                Text("Lange drücken: Vorschau auf der Karte.", style = Type.RowHint, color = Ink.Tertiary)
                Spacer(Modifier.height(12.dp))
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
            }
            items(items, key = { it.id }) { item ->
                ShopRow(item, tier = items.indexOf(item) + 1, owned = shop.owns(item), points = points, accent = accent, onPreview = { onPreview(item) }) { onBuy(item) }
            }
        }
        item {
            Spacer(Modifier.height(20.dp))
            Text("Gekaufte Rahmen wählst du unter Optionen → Karte gestalten.", style = Type.RowHint, color = Ink.Tertiary)
        }
    }
}

@Composable
private fun ShopRow(item: ShopItem, tier: Int, owned: Boolean, points: Int, accent: Color, onPreview: () -> Unit, onBuy: () -> Unit) {
    var armed by remember(owned) { mutableStateOf(false) }
    val missing = item.price - points
    val note = when {
        owned || !armed -> item.hint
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
            FramePreview(item.id, if (owned) accent else Ink.Secondary)
            Spacer(Modifier.width(18.dp))
            Column(Modifier.weight(1f)) {
                Label("Stufe $tier")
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

/** Kleine Hochformat-Karte mit dem Rahmen, statisch (Vorschau soll keinen Akku kosten). */
@Composable
internal fun FramePreview(frameId: String, color: Color) {
    Box(Modifier.size(width = 38.dp, height = 56.dp).background(Ink.Surface).cardFrame(frameId, color, motion = false, scale = 0.35f))
}

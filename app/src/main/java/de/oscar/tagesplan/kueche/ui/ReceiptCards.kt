/*
 * Kassenbon als Karteikarten prüfen.
 */
package de.oscar.tagesplan.kueche.ui

import androidx.compose.animation.core.animate
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.Orientation
import androidx.compose.foundation.gestures.draggable
import androidx.compose.foundation.gestures.rememberDraggableState
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.graphics.graphicsLayer
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.semantics.CustomAccessibilityAction
import androidx.compose.ui.semantics.customActions
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.global.logik.SwipeDismiss.swipeTarget
import de.oscar.tagesplan.global.ui.Field
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.TextAction
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.logik.Currency
import de.oscar.tagesplan.kueche.logik.Ingredient
import de.oscar.tagesplan.kueche.logik.Ingredients.formatAmount
import de.oscar.tagesplan.kueche.logik.Ingredients.formatIngredient
import de.oscar.tagesplan.kueche.logik.MealCosts.formatCents
import de.oscar.tagesplan.kueche.logik.MealCosts.formatEuro
import de.oscar.tagesplan.kueche.logik.MealCosts.parseCents
import de.oscar.tagesplan.kueche.logik.ProductNames.applyNames
import de.oscar.tagesplan.kueche.logik.ProductNames.nameKey
import de.oscar.tagesplan.kueche.logik.ReceiptLine
import de.oscar.tagesplan.kueche.logik.ReceiptOcr.parseReceiptOcr
import de.oscar.tagesplan.kueche.logik.ReceiptParser.CARD_OUT_MS
import de.oscar.tagesplan.kueche.logik.ReceiptParser.parseReceipt
import de.oscar.tagesplan.kueche.logik.ReceiptParser.receiptText
import de.oscar.tagesplan.kueche.logik.ReceiptReview
import kotlinx.coroutines.launch

/** Zustand des Bon-Eintragens; liegt in der Küche, damit er das Scrollen übersteht. */
class ReceiptState {
    /** true = Eingabe offen */
    var open by mutableStateOf(false)
    /** Eingegebene Bon-Zeilen */
    var text by mutableStateOf("")
    /** Laufende Prüfung als Karteikarten; null = keine */
    var review by mutableStateOf<ReceiptReview?>(null)
    /** Bereinigte Bon-Namen je Karte (vor dem Ersetzen durch gemerkte Namen); leer bei Handeingabe. */
    var origin: List<String> = emptyList()

    /**
     * Erkannte Posten als Karten zeigen; bekannte Namen werden ersetzt.
     *
     * @param lines Posten
     * @param learned gemerkte Namenskorrekturen
     */
    fun load(lines: List<ReceiptLine>, learned: Map<String, String>) {
        origin = lines.map { it.item.name }
        review = ReceiptReview(applyNames(lines, learned))
        open = true
    }
}

/**
 * Kassenbon von Hand: eine Zeile je Posten, dann je Posten eine Karteikarte. Nach rechts wischen = übernehmen, nach links
 * = verwerfen, antippen = bearbeiten. Erst die bestätigte Karte geht in Vorrat und Preisliste ([onAccept]).
 * Foto vom Bon: lokale Texterkennung (Tesseract, ohne Netz); nie ML Kit, das Nutzungsdaten ins Netz sendet.
 *
 * @param state Zustand des Bon-Eintrags
 * @param onAccept wird beim Übernehmen aufgerufen
 */
@Composable
internal fun ReceiptEntry(state: ReceiptState, onAccept: (ReceiptLine) -> Unit) {
    val ctx = androidx.compose.ui.platform.LocalContext.current
    val kitchen = remember { KitchenStore(ctx) }
    /** Gemerkte Namens-Korrekturen */
    val learnedNames = remember { mutableStateOf(kitchen.receiptNames) }
    // Foto vom Bon: lokale Texterkennung, Posten nur als Vorschlag (Karteikarten zum Bestätigen); das Foto wird nicht gespeichert.
    val scanner = rememberTextScanner(false, "Keine Posten erkannt. Bon flach, gerade und gut beleuchtet?", { parseReceiptOcr(it).takeIf { l -> l.isNotEmpty() } }, receipt = true) { lines -> state.load(lines, learnedNames.value) }
    if (!state.open) {
        TextAction("Kassenbon eintragen", Ink.Secondary) { state.open = true }
        ScanActions(scanner, "Kassenbon")
        return
    }
    /** Laufende Prüfung als Karteikarten; null = keine */
    val review = state.review
    val close = {
        // Noch nicht geprüfte Posten bleiben als Text stehen, nichts geht verloren.
        state.text = review?.remaining?.joinToString("\n", transform = ::receiptText) ?: state.text
        state.review = null
        state.open = false
    }
    Column {
        val card = review?.current
        when {
            review == null -> {
                Label("Eine Zeile je Posten, z. B. „500 g Nudeln 1,29“")
                BasicTextField(
                    value = state.text,
                    onValueChange = { state.text = it },
                    textStyle = Type.RowTitle.copy(color = Ink.Primary),
                    cursorBrush = SolidColor(Ink.Primary),
                    modifier = Modifier.fillMaxWidth().heightIn(min = 96.dp).padding(vertical = 8.dp),
                )
                Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Track))
                val lines = parseReceipt(state.text)
                Row {
                    TextAction(if (lines.isEmpty()) "Karten prüfen" else "${lines.size} Karten prüfen", if (lines.isEmpty()) Ink.Tertiary else BlockColors.Green) {
                        if (lines.isNotEmpty()) { state.origin = emptyList(); state.review = ReceiptReview(lines) }
                    }
                    Spacer(Modifier.width(24.dp))
                    TextAction("Abbrechen", Ink.Secondary, close)
                }
                ScanActions(scanner, "Kassenbon")
            }
            card != null -> {
                Label("${review.counter} · rechts übernehmen, links verwerfen, antippen bearbeiten")
                key(review.index) {
                    ReceiptCard(
                        card,
                        onAccept = {
                            // Geänderten Namen merken: beim nächsten Bon steht gleich der gewünschte.
                            val raw = state.origin.getOrNull(review.index) ?: card.item.name
                            if (it.item.name != card.item.name && nameKey(raw).isNotEmpty()) {
                                learnedNames.value = learnedNames.value + (nameKey(raw) to it.item.name)
                                kitchen.receiptNames = learnedNames.value
                            }
                            onAccept(it)
                            state.review = review.accept(it)
                        },
                        onDiscard = { state.review = review.discard() },
                    )
                }
                TextAction("Aufhören", Ink.Secondary, close)
            }
            else -> {
                Label("Fertig: ${review.accepted.size} übernommen, ${review.discarded} verworfen")
                review.accepted.forEach {
                    Text(formatIngredient(it.item) + (it.cents?.let { c -> " · ${formatEuro(c)}" } ?: ""), style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 6.dp))
                }
                TextAction("Schließen", BlockColors.Green) {
                    state.text = ""
                    state.review = null
                    state.open = false
                }
            }
        }
    }
}

/**
 * Eine Karteikarte: folgt dem Finger, federt zurück oder fliegt hinaus ([swipeTarget] wie bei der Sperrbildschirm-Karte).
 *
 * @param line Posten des Bons
 * @param onAccept wird beim Übernehmen aufgerufen
 * @param onDiscard wird beim Verwerfen aufgerufen
 */
@Composable
private fun ReceiptCard(line: ReceiptLine, onAccept: (ReceiptLine) -> Unit, onDiscard: () -> Unit) {
    // true = Karte wird bearbeitet
    var editing by remember { mutableStateOf(false) }
    var offset by remember { mutableFloatStateOf(0f) }
    var width by remember { mutableFloatStateOf(1f) }
    // true = Karte fliegt hinaus
    var gone by remember { mutableStateOf(false) }
    val scope = rememberCoroutineScope()
    val fling = with(LocalDensity.current) { 400.dp.toPx() }
    val frame = Modifier
        .padding(vertical = 10.dp)
        .fillMaxWidth()
        .background(Ink.Surface, RoundedCornerShape(8.dp))

    if (editing) {
        var name by remember { mutableStateOf(line.item.name) }
        var amount by remember { mutableStateOf(line.item.amount?.let(::formatAmount).orEmpty()) }
        var unit by remember { mutableStateOf(line.item.unit) }
        var price by remember { mutableStateOf(line.cents?.let { formatCents(it) }.orEmpty()) }
        Column(frame.border(1.dp, Ink.Hairline, RoundedCornerShape(8.dp)).padding(18.dp)) {
            Field("Zutat", name, { name = it })
            Field("Menge", amount, { amount = it }, KeyboardType.Decimal, mono = true)
            Field("Einheit (g, kg, ml, l, Stk …)", unit, { unit = it })
            Field("Preis in ${Currency.symbol}", price, { price = it }, KeyboardType.Decimal, mono = true)
            Row {
                TextAction("Übernehmen", BlockColors.Green) {
                    if (name.isNotBlank()) {
                        val a = amount.replace(',', '.').toDoubleOrNull()?.takeIf { it > 0 }
                        onAccept(ReceiptLine(Ingredient(name.trim(), a, unit.trim()), parseCents(price)))
                    }
                }
                Spacer(Modifier.width(24.dp))
                TextAction("Verwerfen", BlockColors.Red, onDiscard)
            }
        }
        return
    }
    Column(
        frame
            .onSizeChanged { width = it.width.toFloat() }
            .graphicsLayer { translationX = offset; rotationZ = offset / width * 6f }
            .border(1.dp, if (offset > 0) BlockColors.Green else if (offset < 0) BlockColors.Red else Ink.Hairline, RoundedCornerShape(8.dp))
            .draggable(
                orientation = Orientation.Horizontal,
                enabled = !gone,
                state = rememberDraggableState { offset += it },
                onDragStopped = { velocity ->
                    val target = swipeTarget(offset, velocity, width, fling)
                    if (target != 0) gone = true
                    scope.launch {
                        animate(offset, target * width * 1.2f, velocity, if (target == 0) spring() else tween(CARD_OUT_MS)) { v, _ -> offset = v }
                        if (target > 0) onAccept(line) else if (target < 0) onDiscard()
                    }
                },
            )
            .clickable(enabled = !gone, onClickLabel = "Bearbeiten") { editing = true }
            .semantics {
                customActions = listOf(
                    CustomAccessibilityAction("Übernehmen") { onAccept(line); true },
                    CustomAccessibilityAction("Verwerfen") { onDiscard(); true },
                )
            }
            .padding(22.dp),
    ) {
        Text(line.item.name, style = Type.NextTitle, color = Ink.Primary)
        Spacer(Modifier.height(8.dp))
        Text(
            line.item.amount?.let { "${formatAmount(it)} ${line.item.unit}".trimEnd() } ?: "ohne Menge",
            style = Type.RowTitle, color = Ink.Secondary,
        )
        Spacer(Modifier.height(8.dp))
        Text(line.cents?.let(::formatEuro) ?: "ohne Preis", style = Type.Countdown.copy(fontSize = Type.NextTitle.fontSize), color = if (line.cents == null) Ink.Tertiary else Ink.Primary)
    }
}

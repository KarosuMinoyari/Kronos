package de.oscar.tagesplan.ui

import de.oscar.tagesplan.logic.TaskLevel
import de.oscar.tagesplan.logic.OWN_DAILY_BUDGET
import de.oscar.tagesplan.logic.isAutoScored
import de.oscar.tagesplan.data.TodoItem
import de.oscar.tagesplan.data.RatingStore
import de.oscar.tagesplan.R
import android.Manifest
import android.content.Intent
import android.content.pm.PackageManager
import android.net.Uri
import android.os.Build
import android.provider.Settings
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.core.content.ContextCompat
import de.oscar.tagesplan.data.Backgrounds
import de.oscar.tagesplan.data.CardColors
import de.oscar.tagesplan.data.Frames
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.logic.Feature
import de.oscar.tagesplan.logic.Features
import de.oscar.tagesplan.logic.FpsChoices
import de.oscar.tagesplan.logic.SwapStyle
import de.oscar.tagesplan.data.ViewStore
import de.oscar.tagesplan.logic.ShopState
import de.oscar.tagesplan.data.ShopItem
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.logic.formatClock
import de.oscar.tagesplan.logic.parseClock
import de.oscar.tagesplan.logic.validatePlan
import de.oscar.tagesplan.logic.WeekImport
import de.oscar.tagesplan.logic.MAX_IMPORT_BYTES
import de.oscar.tagesplan.data.readImport
import de.oscar.tagesplan.logic.EFFECT_AUTO
import de.oscar.tagesplan.logic.EFFECT_MAX_LEVEL
import de.oscar.tagesplan.logic.EFFECT_OFF
import de.oscar.tagesplan.logic.EFFECT_RENT_DAYS
import de.oscar.tagesplan.logic.EFFECT_RENT_PRICE
import de.oscar.tagesplan.logic.LockEffect
import de.oscar.tagesplan.logic.STREAK_THRESHOLD
import de.oscar.tagesplan.logic.BG_MAX_LEVEL
import de.oscar.tagesplan.logic.backgroundLayers
import de.oscar.tagesplan.logic.backgroundLevel
import de.oscar.tagesplan.logic.backgroundLevelStreak
import de.oscar.tagesplan.logic.effectLevelLabel
import de.oscar.tagesplan.logic.frameLevelLabel
import de.oscar.tagesplan.logic.layerLabel
import de.oscar.tagesplan.logic.rentActive
import de.oscar.tagesplan.logic.rentDaysLeft
import de.oscar.tagesplan.logic.upgradePrice
import java.time.LocalDate
import de.oscar.tagesplan.logic.WeekPlan
import de.oscar.tagesplan.logic.DateMode
import de.oscar.tagesplan.logic.dateLabel
import de.oscar.tagesplan.logic.importSummary
import de.oscar.tagesplan.logic.dayName
import de.oscar.tagesplan.logic.timeOf
import java.time.DayOfWeek
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import java.time.LocalTime

/**
 * Seiten der Optionen: Startseite mit Kacheln, jede Kachel öffnet eine eigene Seite.
 * [feature]: Kachel nur, solange diese Funktion an ist (Optionen → Funktionen).
 */
enum class SettingsPage(val title: String, val hint: String, internal val icon: LineIcon, val feature: Feature? = null) {
    Home("Optionen", "", LineIcon.Gear),
    Features("Funktionen", "Tabs und Bereiche ein- und ausschalten", LineIcon.Toggles),
    Graphics("Grafik", "Rahmen, Farbe, Hintergrund, Bewegung, Übergänge", LineIcon.Graphics),
    Alarm("Wecker", "Weckton, Probe-Wecker, Erlaubnisse", LineIcon.Alarm, Feature.Alarm),
    Lock("Sperrbildschirm", "Karte, Erlaubnisse, Xiaomi", LineIcon.Lock),
    Plan("Tagesplan", "Blöcke, Punkte, Standard", LineIcon.Calendar),
    Kitchen("Küche", "Essenszeiten, Einkauf, Kosten", LineIcon.Kitchen, Feature.Kitchen),
    App("App", "Quests, Punkte, Update, Version", LineIcon.Info),
}

/**
 * Optionen (über das Zahnrad oben links): [page] Home zeigt die Kacheln, sonst die Einstellungen eines Bereichs.
 * [onPlanChange] bekommt nur gültige Pläne; null heißt „Standard wiederherstellen“.
 */
@Composable
fun SettingsScreen(
    page: SettingsPage,
    onOpen: (SettingsPage) -> Unit,
    active: Boolean,
    plan: List<PlanBlock>,
    onPlanChange: (List<PlanBlock>?) -> Unit,
    week: WeekPlan?,
    onImportWeek: (String) -> WeekImport,
    onClearWeek: () -> Unit,
    onRemoveDate: (String?) -> Unit,
    points: Int,
    streak: Int,
    onUpgradeEffect: (LockEffect) -> Unit,
    shop: ShopState,
    onShopChange: (ShopState) -> Unit,
    onResetPoints: () -> Unit,
    onPreview: (ShopItem) -> Unit,
    onUpgradeFrame: (ShopItem) -> Unit,
    todos: List<TodoItem>,
    onTodosChange: (List<TodoItem>) -> Unit,
    questsDown: Boolean = true,
    onQuestsDown: (Boolean) -> Unit = {},
    features: Features = Features(),
    onFeature: (Feature, Boolean) -> Unit = { _, _ -> },
) {
    Column(
        Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(start = 28.dp, end = 28.dp, top = 20.dp, bottom = 40.dp),
    ) {
        if (page != SettingsPage.Home) {
            Section(page.title)
            Spacer(Modifier.height(4.dp))
        }
        when (page) {
            SettingsPage.Home -> SettingsTiles(onOpen, features)
            SettingsPage.Features -> FeatureSettings(features, onFeature)
            SettingsPage.Graphics -> {
                val shopOn = features.isOn(Feature.Shop)
                CardDesignSection(shop, active, streak, onShopChange, onPreview, points, onUpgradeFrame, shopOn)
                Spacer(Modifier.height(44.dp))
                Section("Sperrbildschirm-Effekt")
                EffectSettings(shop, points, onShopChange, onUpgradeEffect, shopOn)
                Spacer(Modifier.height(44.dp))
                Section("Übergang beim Blockwechsel")
                SwapSettings(plan)
            }
            SettingsPage.Alarm -> AlarmSection(active, plan)
            SettingsPage.Lock -> LockCardSection(active)
            SettingsPage.Plan -> {
                PlanEditor(plan, onPlanChange, calendarOn = features.isOn(Feature.Calendar))
                Spacer(Modifier.height(44.dp))
                Section("Wochenplan")
                WeekImportSection(week, onImportWeek, onClearWeek, onRemoveDate, kitchenOn = features.isOn(Feature.Kitchen))
            }
            SettingsPage.Kitchen -> {
                KitchenSettings()
                FoodSettings(todos, onTodosChange)
            }
            SettingsPage.App -> {
                SettingRow(
                    label = "Erledigte Quests nach unten",
                    hint = "Abgehakte Tagesquests gleiten unter die offenen und bleiben dort sichtbar; abgewählt kehren sie an ihren Platz zurück. Aus: sie bleiben an ihrem Platz. Gleiche Wahl wie die Sortierung im Quests-Tab.",
                    value = if (questsDown) "AN" else "AUS",
                    valueColor = if (questsDown) BlockColors.Green else Ink.Tertiary,
                    modifier = Modifier.toggleable(questsDown, role = Role.Switch) { onQuestsDown(it) },
                )
                Spacer(Modifier.height(28.dp))
                ConfirmRow(
                    label = "Punktestand zurücksetzen",
                    detail = "$points P",
                    confirmText = "Punkte wirklich auf 0 setzen? XP, Rang und Saison bleiben. Nochmal tippen.",
                    onConfirm = onResetPoints,
                )
                Spacer(Modifier.height(44.dp))
                Section("Update")
                UpdateSection(active)
            }
        }
        Spacer(Modifier.height(44.dp))
        val context = LocalContext.current
        val version = remember { context.packageManager.getPackageInfo(context.packageName, 0).versionName }
        Label("Kronos $version")
    }
}

/** Große Kacheln, zwei pro Reihe: Icon oben, Name und kurzer Inhalt unten. */
@Composable
private fun SettingsTiles(onOpen: (SettingsPage) -> Unit, features: Features) {
    SettingsPage.entries.drop(1).filter { p -> p.feature?.let(features::isOn) ?: true }.chunked(2).forEach { pair ->
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            pair.forEach { p ->
                Column(
                    Modifier
                        .weight(1f)
                        .height(132.dp)
                        .background(Ink.Surface)
                        .border(1.dp, Ink.Hairline)
                        .clickable(role = Role.Button) { onOpen(p) }
                        .padding(16.dp),
                ) {
                    Icon(p.icon, Ink.Secondary, 24.dp)
                    Spacer(Modifier.weight(1f))
                    Text(p.title, style = Type.RowTitle, color = Ink.Primary, maxLines = 1)
                    Spacer(Modifier.height(2.dp))
                    Text(p.hint, style = Type.RowHint.copy(fontSize = 12.sp), color = Ink.Tertiary, maxLines = 2)
                }
            }
            if (pair.size == 1) Spacer(Modifier.weight(1f))
        }
        Spacer(Modifier.height(10.dp))
    }
}

@Composable
private fun Section(title: String) {
    Label(title, color = Ink.Secondary)
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

/** Zeile mit Text links, kurzem Wert rechts, darunter Trennlinie. */
@Composable
internal fun SettingRow(label: String, value: String, valueColor: Color, modifier: Modifier = Modifier, hint: String? = null) {
    Column(modifier) {
        Row(Modifier.fillMaxWidth().heightIn(min = 56.dp).padding(vertical = 14.dp), verticalAlignment = Alignment.CenterVertically) {
            Column(Modifier.weight(1f)) {
                Text(label, style = Type.RowTitle, color = Ink.Primary)
                hint?.let { Text(it, style = Type.RowHint, color = Ink.Tertiary) }
            }
            Spacer(Modifier.width(12.dp))
            Text(value, style = Type.Clock, color = valueColor)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

// --- Sperrbildschirm ---

@Composable
private fun LockCardSection(active: Boolean) {
    val context = LocalContext.current
    var enabled by remember { mutableStateOf(LockCardService.isEnabled(context)) }
    // Bei Rückkehr aus den Systemeinstellungen ([active] wird wieder true) neu prüfen.
    var recheck by remember { mutableIntStateOf(0) }
    val overlayOk = remember(active, recheck) { Settings.canDrawOverlays(context) }
    val notifyOk = remember(active, recheck) {
        Build.VERSION.SDK_INT < 33 ||
            ContextCompat.checkSelfPermission(context, Manifest.permission.POST_NOTIFICATIONS) == PackageManager.PERMISSION_GRANTED
    }
    val askNotifications = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { recheck++ }
    val openOverlay = { context.startActivity(Intent(Settings.ACTION_MANAGE_OVERLAY_PERMISSION, Uri.parse("package:${context.packageName}"))) }
    val openAppInfo = { context.startActivity(Intent(Settings.ACTION_APPLICATION_DETAILS_SETTINGS, Uri.parse("package:${context.packageName}"))) }

    val ratings = remember { RatingStore(context) }
    var night by remember { mutableStateOf(ratings.nightOn) }
    SettingRow(
        label = "Tages-Rating zum Schlafengehen",
        hint = "Ab der Schlafenszeit zeigt die Karte gedimmt das vorläufige Rating des Tages.",
        value = if (night) "AN" else "AUS",
        valueColor = if (night) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(night, role = Role.Switch) { on -> night = on; ratings.nightOn = on },
    )
    SettingRow(
        label = "Sperrbildschirm-Karte",
        hint = "Erscheint, wenn der Bildschirm ausgeht. Wischen schließt sie (Geste siehe unten).",
        value = if (enabled) "AN" else "AUS",
        valueColor = if (enabled) BlockColors.Green else Ink.Tertiary,
        modifier = Modifier.toggleable(enabled, role = Role.Switch) { on ->
            enabled = on
            LockCardService.setEnabled(context, on)
            if (on && !notifyOk && Build.VERSION.SDK_INT >= 33) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS)
            if (on && !overlayOk) openOverlay()
        },
    )
    val view = remember { de.oscar.tagesplan.data.ViewStore(context) }
    var swipeUp by remember { mutableStateOf(view.lockSwipeUp) }
    SettingRow(
        label = "Karte schließen durch",
        hint = "Nach oben wischen oder zur Seite wischen. Gilt sofort für die Karte.",
        value = if (swipeUp) "NACH OBEN" else "ZUR SEITE",
        valueColor = Ink.Primary,
        modifier = Modifier.toggleable(swipeUp, role = Role.Switch) { on -> swipeUp = on; view.lockSwipeUp = on },
    )
    SettingRow(
        label = "Über anderen Apps anzeigen",
        hint = "Nötig, damit die Karte über dem Sperrbildschirm erscheint.",
        value = if (overlayOk) "OK" else "FEHLT",
        valueColor = if (overlayOk) BlockColors.Green else BlockColors.Red,
        modifier = Modifier.clickable(onClick = openOverlay),
    )
    SettingRow(
        label = "Benachrichtigungen",
        hint = "Zeigt Block und Restzeit dauerhaft an.",
        value = if (notifyOk) "OK" else "FEHLT",
        valueColor = if (notifyOk) BlockColors.Green else BlockColors.Red,
        modifier = Modifier.clickable {
            if (Build.VERSION.SDK_INT >= 33 && !notifyOk) askNotifications.launch(Manifest.permission.POST_NOTIFICATIONS) else openAppInfo()
        },
    )
    SettingRow(
        label = "Xiaomi / HyperOS",
        hint = "Unter App-Info → Weitere Berechtigungen: „Auf Sperrbildschirm anzeigen“ und „Pop-up-Fenster im Hintergrund öffnen“ erlauben. Autostart an, Akku „Keine Einschränkungen“.",
        value = "ÖFFNEN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable(onClick = openAppInfo),
    )
}

// --- Karte gestalten ---

/** Live-Vorschau, gekaufte Rahmen, gekaufte Rahmenfarben und Schalter für die Bewegung. */
@Composable
private fun CardDesignSection(shop: ShopState, active: Boolean, streak: Int, onShopChange: (ShopState) -> Unit, onPreview: (ShopItem) -> Unit, points: Int, onUpgradeFrame: (ShopItem) -> Unit, shopOn: Boolean) {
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
            // Upgrades kosten Punkte: nur mit eingeschaltetem Shop.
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

private val FpsLabels = mapOf(15 to "Sparsam", 30 to "Flüssig", 60 to "Sehr flüssig")

/** Flüssigkeit der Rahmen-Animation: drei Felder nebeneinander, gewähltes mit Strich in der Rahmenfarbe. */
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

// --- Sperrbildschirm-Effekt ---

/**
 * Wahl des Effekts (Automatisch, Aus oder ein gekaufter), je Effekt Restlaufzeit und Stufe mit Schichtzahl, dazu
 * Upgrade auf eine stärkere Stufe gegen Punkte. Seit 1.31.0 gibt es Effekte nur im Shop (keine Streak-Freischaltung).
 */
@Composable
private fun EffectSettings(shop: ShopState, points: Int, onShopChange: (ShopState) -> Unit, onUpgrade: (LockEffect) -> Unit, shopOn: Boolean) {
    val today = LocalDate.now()
    val active = shop.activeEffect(today)
    Text(
        if (shopOn) "Effekte gibt es im Shop: $EFFECT_RENT_PRICE P für $EFFECT_RENT_DAYS Tage. Stärkere Stufen bleiben dauerhaft."
        else "Der Shop ist ausgeschaltet (Optionen → Funktionen). Gekaufte Effekte laufen bis zum Ablauf weiter.",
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

// --- Tagesplan ---

@Composable
private fun PlanEditor(plan: List<PlanBlock>, onPlanChange: (List<PlanBlock>?) -> Unit, calendarOn: Boolean) {
    val blocks = plan.sortedBy { it.start }
    // Index des geöffneten Blocks; blocks.size = neuer Block.
    var editing by remember { mutableStateOf<Int?>(null) }

    Text(
        if (calendarOn) "Verschieben per Ziehen: Kalender → Bearbeiten, Griff ≡ rechts am Block."
        else "Der Baukasten zum Ziehen liegt im Kalender; der ist ausgeschaltet (Optionen → Funktionen). Hier geht alles über Startzeiten.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp),
    )
    blocks.forEachIndexed { i, block ->
        if (editing == i) {
            BlockEditor(
                initial = block,
                canDelete = blocks.size > 1,
                onSave = { edited -> validated(blocks.toMutableList().apply { set(i, edited) }) { onPlanChange(it); editing = null } },
                onDelete = { onPlanChange(blocks.filterIndexed { j, _ -> j != i }); editing = null },
                onCancel = { editing = null },
            )
        } else {
            PlanRow(block) { editing = i }
        }
    }
    if (editing == blocks.size) {
        BlockEditor(
            initial = PlanBlock("", freeTime(blocks), color = BlockColors.All[blocks.size % BlockColors.All.size]),
            canDelete = false,
            onSave = { new -> validated(blocks + new) { onPlanChange(it); editing = null } },
            onDelete = {},
            onCancel = { editing = null },
        )
    } else {
        TextAction("+ Block hinzufügen", Ink.Primary) { editing = blocks.size }
    }
    ConfirmRow(
        label = "Standard wiederherstellen",
        detail = "",
        confirmText = "Eigene Änderungen gehen verloren. Nochmal tippen.",
        onConfirm = { onPlanChange(null); editing = null },
    )
}

/** Wochenplan als JSON-Datei laden (Format: docs/wochenplan-format.md), Übersicht je Tag, entfernen. */
@Composable
private fun WeekImportSection(week: WeekPlan?, onImport: (String) -> WeekImport, onClear: () -> Unit, onRemoveDate: (String?) -> Unit, kitchenOn: Boolean) {
    val context = LocalContext.current
    var message by remember { mutableStateOf<Pair<String, Boolean>?>(null) } // Text, Fehler?
    val pick = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val bytes = readImport(context, uri)
        message = when {
            bytes == null -> "Die Datei ließ sich nicht öffnen." to true
            bytes.size > MAX_IMPORT_BYTES -> "Die Datei ist zu groß (über 1 MB)." to true
            else -> when (val r = onImport(bytes.toString(Charsets.UTF_8))) {
                is WeekImport.Ok -> (
                    if (!r.hasWeek) importSummary(r, hadWeek = true)
                    else "Wochenplan geladen: ${r.week.days.values.sumOf { it.entries.size }} Termine, " +
                        "${r.week.days.values.count { it.template != null }} Tage mit eigener Vorlage" +
                        (if (r.newDates > 0) ", ${r.newDates} ${if (r.newDates == 1) "Datum" else "Daten"}." else ".")
                    ) to false
                is WeekImport.Error -> "Nicht geladen: ${r.message} Der bisherige Plan bleibt." to true
            }
        }
    }
    val template = remember { context.resources.openRawResource(R.raw.wochenplan_vorlage).use { it.readBytes().toString(Charsets.UTF_8) } }
    val save = rememberLauncherForActivityResult(ActivityResultContracts.CreateDocument("application/json")) { uri ->
        if (uri == null) return@rememberLauncherForActivityResult
        val ok = runCatching { context.contentResolver.openOutputStream(uri)!!.use { it.write(template.toByteArray(Charsets.UTF_8)) } }.isSuccess
        message = if (ok) "Vorlage gespeichert. Anpassen und über „Wochenplan laden“ einlesen." to false else "Vorlage ließ sich nicht speichern." to true
    }
    Text(
        "Termine je Wochentag aus einer JSON-Datei, auf Wunsch mit eigener Tagesvorlage. Sie liegen über dem Tagesplan des Tages; an Tagen ohne Eintrag gilt der normale Tagesplan. " +
            "Einzelne Daten und Zeiträume (z. B. Prüfung, Feiertag, Ferien) gehen dem Wochentag vor.",
        style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp),
    )
    if (week != null && (week.validFrom != null || week.validTo != null)) {
        val today = LocalDate.now()
        SettingRow(
            label = "Wochentage gelten",
            value = if (week.inPeriod(today)) "JETZT" else "NICHT JETZT",
            valueColor = if (week.inPeriod(today)) Ink.Secondary else Ink.Tertiary,
            hint = listOfNotNull(week.validFrom?.let { "ab " + dateLabel(it) }, week.validTo?.let { "bis " + dateLabel(it) }).joinToString(" "),
        )
    }
    if (week != null && week.days.isNotEmpty()) {
        DayOfWeek.entries.forEach { day ->
            val d = week.days[day]
            val entries = d?.entries.orEmpty()
            val template = d?.template?.let { "Eigene Vorlage (${it.size} Blöcke)" }
            SettingRow(
                label = dayName(day),
                value = if (entries.isEmpty()) "—" else "${entries.size}",
                valueColor = if (entries.isEmpty()) Ink.Tertiary else Ink.Secondary,
                hint = (listOfNotNull(template) + entries.map { formatClock(timeOf(it.fromMin)) + " " + it.title }).joinToString(" · ").ifBlank { null },
            )
        }
    }
    if (week != null) DateEntries(week, onRemoveDate)
    SettingRow(
        label = if (week == null) "Wochenplan laden" else "Neue Datei laden",
        hint = "JSON-Datei vom Handy wählen. Mit „wochenplan“ ersetzt sie die Wochentage; Einträge unter „daten“ kommen zu den bisherigen dazu (gleicher Tag: der neue gilt).",
        value = "WÄHLEN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable { pick.launch(arrayOf("application/json", "text/*", "application/octet-stream")) },
    )
    SettingRow(
        label = "Vorlage als Datei",
        hint = "Beispiel-Wochenplan (Termine, Tagesvorlage mit Nap-Wecker) als JSON-Datei speichern, z. B. in Downloads. Format: docs/wochenplan-format.md.",
        value = "SPEICHERN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable { save.launch("kronos-wochenplan.json") },
    )
    SettingRow(
        label = "Vorlage kopieren",
        hint = "Derselbe JSON-Text in die Zwischenablage, z. B. zum Einfügen in einen KI-Chat.",
        value = "KOPIEREN",
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable {
            context.getSystemService(android.content.ClipboardManager::class.java)
                .setPrimaryClip(android.content.ClipData.newPlainText("Kronos Wochenplan", template))
            message = "Vorlage kopiert." to false
        },
    )
    message?.let { (text, error) ->
        Text(text, style = Type.RowHint, color = if (error) BlockColors.Red else BlockColors.Green, modifier = Modifier.padding(vertical = 8.dp))
    }
    // Ohne Küche gibt es deren Seite nicht: der Schalter steht dann hier.
    if (kitchenOn) Text("Die Frage zur Abend-Wahl steht unter Optionen → Küche.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp))
    else EveningAskRow()
    if (week != null) {
        ConfirmRow(
            label = "Wochenplan entfernen",
            detail = "",
            confirmText = "Wochentage und alle Daten löschen? Nochmal tippen.",
            onConfirm = { onClear(); message = null },
        )
    }
}

/** Einträge unter „daten“, die heute oder später gelten; antippen und nochmal tippen entfernt einen. */
@Composable
private fun DateEntries(week: WeekPlan, onRemove: (String?) -> Unit) {
    val today = LocalDate.now()
    val upcoming = week.dates.filter { !it.to.isBefore(today) }
    if (week.dates.isEmpty()) return
    Text("Einzelne Daten", style = Type.RowHint, color = Ink.Secondary, modifier = Modifier.padding(top = 16.dp, bottom = 4.dp))
    if (upcoming.isEmpty()) Text("Keine kommenden Daten.", style = Type.RowHint, color = Ink.Tertiary, modifier = Modifier.padding(vertical = 8.dp))
    upcoming.forEach { e ->
        var armed by remember(e.key) { mutableStateOf(false) }
        val what = listOfNotNull(
            e.note.ifBlank { null },
            if (e.mode == DateMode.Replace) "ohne Wochentag" else e.like?.let { "wie ${dayName(it)}" },
            e.day.template?.let { "eigene Vorlage (${it.size} Blöcke)" },
            e.day.evening?.let { "eigene Abend-Wahl" },
        ) + e.day.entries.map { formatClock(timeOf(it.fromMin)) + " " + it.title }
        SettingRow(
            label = dateLabel(e.from, e.to),
            value = if (armed) "ENTFERNEN?" else if (e.covers(today)) "HEUTE" else "",
            valueColor = if (armed) BlockColors.Red else Ink.Secondary,
            hint = if (armed) "Nochmal tippen entfernt diesen Eintrag." else what.joinToString(" · ").ifBlank { "Wochentag wie gewohnt" },
            modifier = Modifier.clickable {
                if (armed) onRemove(e.key)
                armed = !armed
            },
        )
    }
    ConfirmRow(
        label = "Alle Daten entfernen",
        detail = "",
        confirmText = "Einträge aller Daten löschen, die Wochentage bleiben? Nochmal tippen.",
        onConfirm = { onRemove(null) },
    )
}

/** Ruft [ok] nur mit gültigem Plan auf; sonst Fehlertext. Rückgabe: Fehler oder null. */
private fun validated(plan: List<PlanBlock>, ok: (List<PlanBlock>) -> Unit): String? {
    val error = validatePlan(plan)
    if (error == null) ok(plan)
    return error
}

/** Erste volle halbe Stunde ab 12:00, die noch frei ist. */
private fun freeTime(blocks: List<PlanBlock>): LocalTime {
    val taken = blocks.map { it.start }.toSet()
    return (0 until 48).map { LocalTime.NOON.plusMinutes(30L * it) }.first { it !in taken }
}

@Composable
private fun PlanRow(block: PlanBlock, onClick: () -> Unit) {
    Column(Modifier.clickable(onClick = onClick)) {
        Row(Modifier.fillMaxWidth().heightIn(min = 52.dp).padding(vertical = 12.dp), verticalAlignment = Alignment.CenterVertically) {
            Text(formatClock(block.start), style = Type.Clock, color = Ink.Secondary, modifier = Modifier.width(52.dp))
            Box(Modifier.size(8.dp).background(block.color, RoundedCornerShape(2.dp)))
            Spacer(Modifier.width(14.dp))
            Text(block.title, style = Type.RowTitle, color = Ink.Primary, modifier = Modifier.weight(1f))
            if (block.points > 0) Text(if (isAutoScored(block)) "+${block.points} P  " else "${TaskLevel.forPoints(block.points)?.label.orEmpty()}  ", style = Type.Clock, color = Ink.Tertiary)
            Text("›", style = Type.RowTitle, color = Ink.Tertiary)
        }
        Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    }
}

/** Aufgeklappter Editor für einen Block. [onSave] gibt einen Fehlertext zurück oder null. */
@Composable
internal fun BlockEditor(
    initial: PlanBlock,
    canDelete: Boolean,
    onSave: (PlanBlock) -> String?,
    onDelete: () -> Unit,
    onCancel: () -> Unit,
) {
    var title by remember { mutableStateOf(initial.title) }
    var hint by remember { mutableStateOf(initial.hint.orEmpty()) }
    var time by remember { mutableStateOf(formatClock(initial.start)) }
    var color by remember { mutableStateOf(initial.color) }
    var points by remember { mutableStateOf(initial.points.toString()) }
    var error by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(title, hint, time, color) { error = null }

    Column(
        Modifier
            .padding(vertical = 12.dp)
            .fillMaxWidth()
            .background(Ink.Surface, RoundedCornerShape(16.dp))
            .border(1.dp, color.copy(alpha = 0.6f), RoundedCornerShape(16.dp))
            .padding(18.dp),
    ) {
        Field("Start", time, { time = it }, KeyboardType.Number, mono = true)
        Field("Name", title, { title = it })
        Field("Hinweis (optional)", hint, { hint = it })
        // Aufstehen und Schlafen zählt der Wecker mit ihren Punkten; alle anderen Blöcke bringen XP nach Stufe (seit 1.46.0).
        if (isAutoScored(PlanBlock(title.trim(), initial.start))) {
            Field("Punkte (Wecker bzw. Schlaf-Wertung)", points, { points = it.filter(Char::isDigit).take(3) }, KeyboardType.Number, mono = true)
        } else {
            val level = TaskLevel.forPoints(points.toIntOrNull() ?: 0)
            SortChips(listOf<TaskLevel?>(null) + TaskLevel.entries, level, { it?.let { l -> "${l.label} ${l.xp}" } ?: "Keine" }, title = "„Erledigt“") {
                points = (it?.xp ?: 0).toString()
            }
            Text("XP fürs Abhaken unter Heute; zählt zum Tagesbudget von $OWN_DAILY_BUDGET XP.", style = Type.RowHint, color = Ink.Tertiary)
            Spacer(Modifier.height(18.dp))
        }
        Label("Farbe")
        Spacer(Modifier.height(10.dp))
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween) {
            BlockColors.All.forEachIndexed { i, c ->
                val selected = c == color
                Box(
                    Modifier
                        .size(26.dp)
                        .semantics { contentDescription = "Farbe ${i + 1}" }
                        .selectable(selected, role = Role.RadioButton) { color = c }
                        .then(if (selected) Modifier.border(2.dp, Ink.Primary, RoundedCornerShape(6.dp)) else Modifier)
                        .padding(4.dp)
                        .background(c, RoundedCornerShape(3.dp)),
                )
            }
        }
        error?.let {
            Spacer(Modifier.height(14.dp))
            Text(it, style = Type.RowHint, color = BlockColors.Red)
        }
        Spacer(Modifier.height(10.dp))
        Row(verticalAlignment = Alignment.CenterVertically) {
            TextAction("Übernehmen", BlockColors.Green) {
                val start = parseClock(time)
                error = if (start == null) {
                    "Startzeit als HH:MM eingeben, z. B. 06:15."
                } else {
                    onSave(PlanBlock(title.trim(), start, hint.trim().ifBlank { null }, color, points.toIntOrNull() ?: 0))
                }
            }
            Spacer(Modifier.width(24.dp))
            TextAction("Abbrechen", Ink.Secondary, onCancel)
            Spacer(Modifier.weight(1f))
            if (canDelete) TextAction("Löschen", BlockColors.Red, onDelete)
        }
    }
}

@Composable
internal fun Field(label: String, value: String, onChange: (String) -> Unit, keyboard: KeyboardType = KeyboardType.Text, mono: Boolean = false) {
    Label(label)
    Spacer(Modifier.height(6.dp))
    val style: TextStyle = (if (mono) Type.Countdown.copy(fontSize = Type.RowTitle.fontSize) else Type.RowTitle).copy(color = Ink.Primary)
    BasicTextField(
        value = value,
        onValueChange = onChange,
        singleLine = true,
        textStyle = style,
        cursorBrush = SolidColor(Ink.Primary),
        keyboardOptions = KeyboardOptions(keyboardType = keyboard),
        modifier = Modifier.fillMaxWidth().padding(vertical = 4.dp),
    )
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Track))
    Spacer(Modifier.height(18.dp))
}

@Composable
internal fun TextAction(text: String, color: Color, onClick: () -> Unit) {
    Box(Modifier.heightIn(min = 48.dp).clickable(onClick = onClick).padding(vertical = 14.dp), contentAlignment = Alignment.CenterStart) {
        Label(text, color = color)
    }
}

/** Gefährliche Aktion: erster Tipp fragt nach, zweiter führt aus. */
@Composable
internal fun ConfirmRow(label: String, detail: String, confirmText: String, onConfirm: () -> Unit) {
    var armed by remember { mutableStateOf(false) }
    SettingRow(
        label = label,
        hint = if (armed) confirmText else null,
        value = detail,
        valueColor = Ink.Secondary,
        modifier = Modifier.clickable {
            if (armed) onConfirm()
            armed = !armed
        },
    )
}

// --- Übergang beim Blockwechsel ---

/**
 * Übergang beim Blockwechsel: Zufall (Standard) oder ein fester Stil; darunter pro Phase (Blockname) ein eigener Stil,
 * Antippen wechselt reihum (wie oben → Überblenden → … → wie oben). Gilt für Heute und die Karte, nur mit „Bewegung“.
 */
@Composable
private fun SwapSettings(plan: List<PlanBlock>) {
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

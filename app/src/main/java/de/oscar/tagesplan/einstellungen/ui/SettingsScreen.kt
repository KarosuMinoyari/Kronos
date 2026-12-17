/*
 * Optionen: Kacheln und Seiten.
 */
package de.oscar.tagesplan.einstellungen.ui

import de.oscar.tagesplan.tagesplan.logik.ImportNotice
import de.oscar.tagesplan.global.logik.Features
import de.oscar.tagesplan.global.logik.Feature
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.ShopItem
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.LockEffect
import de.oscar.tagesplan.global.logik.ShopState
import de.oscar.tagesplan.global.logik.WeekPlan
import de.oscar.tagesplan.global.ui.ConfirmRow
import de.oscar.tagesplan.global.ui.Icon
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.LineIcon
import de.oscar.tagesplan.global.ui.SettingRow
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.ui.KitchenSettings
import de.oscar.tagesplan.nachtmodus.ui.NightSection
import de.oscar.tagesplan.tagesplan.ui.PlanEditor
import de.oscar.tagesplan.tagesplan.ui.WeekImportSection

/**
 * Seiten der Optionen: Startseite mit Kacheln, jede Kachel öffnet eine eigene Seite.
 *
 * @property title Titel
 * @property hint kurzer Hinweistext
 * @property icon Symbol
 * @property feature Kachel nur, solange diese Funktion an ist; null = immer
 */
enum class SettingsPage(val title: String, val hint: String, internal val icon: LineIcon, val feature: Feature? = null) {
    Home("Optionen", "", LineIcon.Gear),
    Features("Funktionen", "Tabs und Bereiche ein- und ausschalten", LineIcon.Toggles),
    Graphics("Grafik", "Rahmen, Farbe, Hintergrund, Bewegung, Übergänge", LineIcon.Graphics),
    Alarm("Wecker", "Weckton, Probe-Wecker, Erlaubnisse", LineIcon.Alarm, Feature.Alarm),
    Lock("Sperrbildschirm", "Karte, Erlaubnisse, Xiaomi", LineIcon.Lock),
    Plan("Tagesplan", "Blöcke, Punkte, Standard", LineIcon.Calendar),
    Kitchen("Küche", "Essenszeiten, Einkauf, Kosten", LineIcon.Kitchen, Feature.Kitchen),
    Night("Nachtmodus", "Nachtuhr, App-Sperre", LineIcon.Moon, Feature.NightMode),
    App("App", "Quests, Punkte, Update, Version", LineIcon.Info),
}

/**
 * Optionen (über das Zahnrad oben links): [page] Home zeigt die Kacheln, sonst die Einstellungen eines Bereichs.
 * [onPlanChange] bekommt nur gültige Pläne; null heißt „Standard wiederherstellen“.
 *
 * @param page offene Optionsseite
 * @param onOpen wird beim Öffnen aufgerufen
 * @param active true, solange der Bildschirm sichtbar ist
 * @param plan Blöcke des Tagesplans
 * @param onPlanChange wird mit dem geänderten Plan aufgerufen
 * @param week Wochenplan
 * @param onImportWeek wird mit dem Text eines Wochenplans aufgerufen
 * @param onClearWeek wird zum Entfernen des Wochenplans aufgerufen
 * @param onRemoveDate entfernt einen Eintrag unter „daten“, null = alle
 * @param points Punkte
 * @param streak aktueller Streak in Tagen
 * @param onUpgradeEffect wird zum Aufwerten eines Effekts aufgerufen
 * @param shop Käufe und Auswahl aus dem Shop
 * @param onShopChange wird mit dem geänderten Shop-Stand aufgerufen
 * @param onResetPoints wird zum Zurücksetzen der Punkte aufgerufen
 * @param onPreview wird für die Vollbild-Vorschau aufgerufen
 * @param onUpgradeFrame wird zum Aufwerten eines Rahmens aufgerufen
 * @param todos Einträge der To-do-Liste
 * @param onTodosChange wird mit der geänderten To-do-Liste aufgerufen
 * @param questsDown true = Erledigtes rutscht nach unten
 * @param onQuestsDown wird beim Umschalten dieser Option aufgerufen
 * @param features Stand der Funktions-Schalter
 * @param onFeature wird beim Umschalten einer Funktion aufgerufen
 */
@Composable
fun SettingsScreen(
    page: SettingsPage,
    onOpen: (SettingsPage) -> Unit,
    active: Boolean,
    plan: List<PlanBlock>,
    onPlanChange: (List<PlanBlock>?) -> Unit,
    week: WeekPlan?,
    onImportWeek: (String) -> ImportNotice,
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
            SettingsPage.Night -> NightSection(active)
            SettingsPage.Plan -> {
                PlanEditor(plan, onPlanChange, calendarOn = features.isOn(Feature.Calendar))
                Spacer(Modifier.height(44.dp))
                Section("Wochenplan")
                val kitchenOff = !features.isOn(Feature.Kitchen)
                WeekImportSection(week, onImportWeek, onClearWeek, onRemoveDate, eveningAsk = if (kitchenOff) ({ EveningAskRow() }) else null)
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
                    confirmText = "Punkte auf 0 setzen? XP und Rang bleiben. Nochmal tippen.",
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

/**
 * Große Kacheln, zwei pro Reihe: Icon oben, Name und kurzer Inhalt unten.
 *
 * @param onOpen wird beim Öffnen aufgerufen
 * @param features Stand der Funktions-Schalter
 */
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

/**
 * Zwischenüberschrift mit Trennlinie.
 *
 * @param title Titel
 */
@Composable
private fun Section(title: String) {
    Label(title, color = Ink.Secondary)
    Spacer(Modifier.height(10.dp))
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

/*
 * Kopfzeile, Navigation und Banner des Rahmens.
 */
package de.oscar.tagesplan.app

import de.oscar.tagesplan.global.logik.Features
import de.oscar.tagesplan.global.logik.Feature
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.einstellungen.ui.SettingsPage
import de.oscar.tagesplan.global.logik.Backdrops.BG_MAX_LEVEL
import de.oscar.tagesplan.global.ui.Icon
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.LineIcon
import de.oscar.tagesplan.global.ui.theme.BlockColors
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.quests.ui.BalanceBadge
import de.oscar.tagesplan.quests.ui.CoinFx
import de.oscar.tagesplan.tagesplan.logik.ImportNotice
import kotlinx.coroutines.delay

/**
 * Untere Leiste, links nach rechts. Optionen ist seit 1.15.0 kein Tab mehr (Zahnrad oben links).
 *
 * @property label Beschriftung
 * @property icon Symbol
 * @property feature Funktion, zu der der Tab gehört; null = immer da
 */
internal enum class Tab(val label: String, val icon: LineIcon, val feature: Feature? = null) {
    Heute("Heute", LineIcon.Home),
    Kalender("Kalender", LineIcon.Calendar, Feature.Calendar),
    Quests("Quests", LineIcon.Scroll, Feature.Quests),
    Kueche("Küche", LineIcon.Kitchen, Feature.Kitchen),
    Shop("Shop", LineIcon.Shop, Feature.Shop),
}

/**
 * Tabs, deren Funktion an ist, in fester Reihenfolge.
 *
 * @param features Stand der Schalter
 * @return sichtbare Tabs
 */
internal fun visibleTabs(features: Features): List<Tab> = Tab.entries.filter { t -> t.feature?.let(features::isOn) ?: true }

/**
 * Gewählter Tab nach einer Änderung der Schalter.
 *
 * @param tab bisher gewählter Tab
 * @param features Stand der Schalter
 * @return [tab], oder Heute, wenn er abgeschaltet wurde
 */
internal fun keepTab(tab: Tab, features: Features): Tab = if (tab in visibleTabs(features)) tab else Tab.Heute

/**
 * Kurze Meldung nach einem Import über das Teilen-Menü; verschwindet nach einigen Sekunden oder mit ×.
 *
 * @param notice anzuzeigende Meldung
 * @param onDone wird nach Abschluss aufgerufen
 */
@Composable
internal fun NoticeBanner(notice: ImportNotice, onDone: () -> Unit) {
    LaunchedEffect(notice) {
        delay(if (notice.error) 12_000 else 6_000) // Fehler länger lesbar
        onDone()
    }
    Row(Modifier.fillMaxWidth().heightIn(min = 44.dp).padding(start = 22.dp), verticalAlignment = Alignment.CenterVertically) {
        Box(Modifier.size(6.dp).background(if (notice.error) BlockColors.Red else BlockColors.Green))
        Spacer(Modifier.width(10.dp))
        Text(notice.text, style = Type.RowHint, color = if (notice.error) BlockColors.Red else Ink.Primary, modifier = Modifier.weight(1f).padding(vertical = 8.dp))
        Box(
            Modifier.size(44.dp).semantics { contentDescription = "Ausblenden" }.clickable(role = Role.Button, onClick = onDone),
            contentAlignment = Alignment.Center,
        ) {
            Text("×", style = Type.RowTitle, color = Ink.Tertiary)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

/**
 * Schmale Zeile unter der Kopfzeile: neue Version gefunden. Antippen öffnet Optionen → App (Hinweise, Download), × blendet aus.
 *
 * @param tag Release-Tag
 * @param onOpen wird beim Öffnen aufgerufen
 * @param onHide wird beim Ausblenden aufgerufen
 */
@Composable
internal fun UpdateBanner(tag: String, onOpen: () -> Unit, onHide: () -> Unit) {
    Row(
        Modifier.fillMaxWidth().height(44.dp).clickable(role = Role.Button, onClick = onOpen).padding(start = 22.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Box(Modifier.size(6.dp).background(BlockColors.Green))
        Spacer(Modifier.width(10.dp))
        Label("Update $tag verfügbar", color = Ink.Primary)
        Spacer(Modifier.weight(1f))
        Label("Ansehen", color = BlockColors.Green)
        Box(
            Modifier.size(44.dp).semantics { contentDescription = "Ausblenden" }.clickable(role = Role.Button, onClick = onHide),
            contentAlignment = Alignment.Center,
        ) {
            Text("×", style = Type.RowTitle, color = Ink.Tertiary)
        }
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

/**
 * Kopfzeile auf allen Hauptbildschirmen: Zahnrad (bzw. Zurück in den Optionen) links, Guthaben rechts. Scrollt nicht mit.
 *
 * @param settings offene Optionsseite, null = keine
 * @param fx Zustand der Münz-Animation
 * @param onGear wird beim Zahnrad aufgerufen
 * @param onBack wird beim Zurück-Pfeil aufgerufen
 */
@Composable
internal fun TopBar(settings: SettingsPage?, fx: CoinFx, onGear: () -> Unit, onBack: () -> Unit) {
    Row(Modifier.fillMaxWidth().height(56.dp).padding(start = 12.dp, end = 18.dp), verticalAlignment = Alignment.CenterVertically) {
        val inSettings = settings != null
        Box(
            Modifier
                .size(48.dp)
                .semantics { contentDescription = if (inSettings) "Zurück" else "Optionen" }
                .clickable(role = Role.Button, onClick = if (inSettings) onBack else onGear),
            contentAlignment = Alignment.Center,
        ) {
            Icon(if (inSettings) LineIcon.Back else LineIcon.Gear, if (inSettings) Ink.Primary else Ink.Secondary)
        }
        if (settings != null) {
            Spacer(Modifier.width(4.dp))
            Label(settings.title, color = Ink.Primary)
        }
        Spacer(Modifier.weight(1f))
        BalanceBadge(fx)
    }
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
}

/**
 * Leiste unten: Linien-Icon über kurzer Beschriftung; [selected] null = gerade Optionen offen (nichts markiert).
 *
 * @param tabs anzuzeigende Tabs
 * @param selected aktuell gewählter Eintrag
 * @param accent Akzentfarbe
 * @param onSelect wird mit der Auswahl aufgerufen
 */
@Composable
internal fun TabBar(tabs: List<Tab>, selected: Tab?, accent: Color, onSelect: (Tab) -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    Row(Modifier.fillMaxWidth().height(64.dp)) {
        tabs.forEach { t ->
            val isSelected = t == selected
            val color = if (isSelected) Ink.Primary else Ink.Tertiary
            Column(
                Modifier.weight(1f).height(64.dp).selectable(isSelected, role = Role.Tab) { onSelect(t) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Strich oben in der Farbe des laufenden Blocks markiert den aktiven Bereich.
                Box(Modifier.width(24.dp).height(2.dp).background(if (isSelected) accent else Ink.Background))
                Spacer(Modifier.weight(1f))
                Icon(t.icon, color, 22.dp)
                Spacer(Modifier.height(4.dp))
                Text(
                    t.label.uppercase(),
                    style = Type.Label.copy(fontSize = 10.sp, letterSpacing = 0.08.em),
                    color = color,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/**
 * Seitenanzeige der Stufen-Vorschau: ein Punkt je Stufe, darunter Stufe und Schichtzahl.
 *
 * @param level Stufe (1 bis 3)
 * @param label Beschriftung
 */
@Composable
internal fun LevelDots(level: Int, label: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (1..BG_MAX_LEVEL).forEach { Box(Modifier.size(6.dp).background(if (it == level) Ink.Primary else Ink.Track, CircleShape)) }
        }
        Spacer(Modifier.height(6.dp))
        Label("$label · wischen", color = Ink.Secondary)
    }
}

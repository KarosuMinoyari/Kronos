package de.oscar.tagesplan.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalContext
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.data.QuestStore
import de.oscar.tagesplan.data.ShopCategory
import de.oscar.tagesplan.data.ShopItem
import de.oscar.tagesplan.data.ShopStore
import de.oscar.tagesplan.lock.LockCard
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.material3.Text
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.ui.theme.Type
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.logic.QuestState
import de.oscar.tagesplan.logic.blockQuest
import de.oscar.tagesplan.logic.completeTodo
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.data.BreakfastId
import de.oscar.tagesplan.data.TodoStore
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.logic.dinnerHint
import de.oscar.tagesplan.logic.dinnerOn
import androidx.compose.runtime.LaunchedEffect
import de.oscar.tagesplan.logic.millisToNextMinute
import de.oscar.tagesplan.logic.planStatusAt
import de.oscar.tagesplan.ui.theme.Ink
import kotlinx.coroutines.delay
import java.time.LocalDateTime

// "Optionen" statt "Einstellungen": fünf Tabs, das lange Wort passt nicht in die Leiste.
private enum class Tab(val label: String) { Heute("Heute"), Kalender("Kalender"), Quests("Quests"), Shop("Shop"), Optionen("Optionen") }

/**
 * Rahmen der App: Inhalt plus schlichte Leiste unten.
 * @param active nur solange true, läuft die Uhr – genau zum Minutenwechsel.
 */
@Composable
fun KronosApp(active: Boolean, questStore: QuestStore, planStore: PlanStore, shopStore: ShopStore) {
    val context = LocalContext.current
    val now = rememberNow(active)
    var tab by rememberSaveable { mutableStateOf(Tab.Heute) }
    // Beim Start entfernte Shop-Artikel erstatten (idempotent, danach gespeichert).
    val start = remember {
        shopStore.load().withoutRetired(questStore.load()).also { (s, q) ->
            shopStore.save(s)
            questStore.save(q)
        }
    }
    var quests by remember { mutableStateOf(start.second) }
    var plan by remember { mutableStateOf(planStore.load()) }
    var shop by remember { mutableStateOf(start.first) }
    var preview by remember { mutableStateOf<ShopItem?>(null) }
    val todoStore = remember { TodoStore(context) }
    var todos by remember { mutableStateOf(todoStore.load()) }
    val kitchenStore = remember { KitchenStore(context) }
    var kitchen by rememberSaveable { mutableStateOf(false) }
    var kitchenVersion by remember { mutableStateOf(0) }
    val cookHint = remember(kitchenVersion, now.toLocalDate()) { dinnerHint(dinnerOn(kitchenStore.dinner, kitchenStore.dishes, now.toLocalDate())) }
    // Wecker (eigene Activity) kann Punkte gutgeschrieben haben, während die App verdeckt war: beim Zurückkommen neu laden.
    LaunchedEffect(active) { if (active) quests = questStore.load() }
    // Eine Stelle für alle Planänderungen (Baukasten, Editor in Optionen): speichern, Karte und Benachrichtigung sofort neu. null = Standard.
    val changePlan: (List<PlanBlock>?) -> Unit = { changed ->
        if (changed == null) planStore.reset() else planStore.save(changed)
        plan = planStore.load()
        LockCardService.refresh(context)
        Alarm.sync(context) // Weckzeit folgt dem Plan
    }
    val accent = planStatusAt(now.toLocalTime(), plan).current.color

    Box(Modifier.fillMaxSize()) {
        Column(Modifier.fillMaxSize().background(Ink.Background).safeDrawingPadding()) {
            Box(Modifier.weight(1f)) {
                when (tab) {
                    Tab.Heute -> StartScreen(
                        now = now.toLocalTime(),
                        plan = plan,
                        doneToday = quests.doneOn(now.toLocalDate()),
                        onToggleBlock = { block ->
                            quests = quests.toggle(blockQuest(block), LocalDateTime.now().toLocalDate())
                            questStore.save(quests)
                        },
                        backgroundId = shop.backgroundItem.id.takeIf { shop.backgroundOn },
                        animate = active && shop.motion,
                        fps = shop.fps,
                        cookHint = cookHint,
                    )
                    Tab.Kalender -> CalendarScreen(now, plan, onPlanChange = changePlan, cookHint = cookHint)
                    Tab.Quests -> Column {
                        SubTabs(kitchen) { kitchen = it }
                        if (kitchen) KitchenScreen(now.toLocalDate()) { kitchenVersion++ } else QuestsScreen(
                        points = quests.points,
                        doneToday = quests.doneOn(now.toLocalDate()),
                        onToggle = { quest ->
                            // Datum frisch holen: die Uhr steht still, solange die App im Hintergrund war.
                            quests = quests.toggle(quest, LocalDateTime.now().toLocalDate())
                            questStore.save(quests)
                        },
                        todos = todos,
                        onToggleTodo = { item ->
                            quests = completeTodo(quests, item, LocalDateTime.now().toLocalDate())
                            questStore.save(quests)
                            if (item.id == BreakfastId) Alarm.sync(context) // Frühstück beendet bzw. erlaubt wieder die Wiederholungen
                        },
                        onTodosChange = {
                            todos = it
                            todoStore.save(it)
                        },
                        morningSummary = AlarmStore(context).let { s -> s.summary.takeIf { s.scoredOn == now.toLocalDate() } },
                    )
                    }
                    Tab.Shop -> ShopScreen(quests.points, shop, onPreview = { preview = it }) { item ->
                        shop.buy(item, quests)?.let { (s, q) ->
                            shop = s
                            quests = q
                            shopStore.save(s)
                            questStore.save(q)
                        }
                    }
                    Tab.Optionen -> SettingsScreen(
                        active = active,
                        plan = plan,
                        onPlanChange = changePlan,
                        points = quests.points,
                        shop = shop,
                        onShopChange = {
                            shop = it
                            shopStore.save(it)
                        },
                        onResetPoints = {
                            quests = QuestState()
                            questStore.save(quests)
                        },
                    )
                }
            }
            TabBar(tab, accent) { tab = it }
        }

        // Vollbild-Vorschau eines Rahmens (Long-Press im Shop): wie die Sperrbildschirm-Karte, Bewegung immer an, kostenlos.
        preview?.let { item ->
            val close = { preview = null }
            BackHandler(onBack = close)
            Box(Modifier.fillMaxSize().pointerInput(item) { detectTapGestures { close() } }) {
                // Rahmen: diesen Rahmen in deiner Farbe. Farbe: deinen Rahmen in dieser Farbe. Auch Ungekauftes.
                // Vorschau zeigt den gedrückten Artikel, alles andere wie gewählt. Hintergrund in der Vorschau immer sichtbar.
                val frameId = if (item.category == ShopCategory.Frame) item.id else shop.frameItem.id
                val paint = cardPaint(if (item.category == ShopCategory.Color) item.id else shop.colorItem.id)
                val backgroundId = if (item.category == ShopCategory.Background) item.id else shop.backgroundItem.id.takeIf { shop.backgroundOn }
                LockCard(now, plan, frameId, paint, motion = active, fps = shop.fps, backgroundId = backgroundId, onDismiss = close) {
                    Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                        Label("Vorschau")
                        Spacer(Modifier.width(10.dp))
                        Label(item.name, color = Ink.Secondary)
                        Spacer(Modifier.weight(1f))
                        Text(if (item.price == 0) "GRATIS" else "${item.price} P", style = Type.Clock, color = Ink.Secondary)
                    }
                }
            }
        }
    }
}

/**
 * Aktuelle Uhrzeit, neu genau zum Minutenwechsel. Läuft nur, solange [active];
 * beim Wechsel auf true sofort neu (Handler-Pausen im Tiefschlaf nachholen).
 */
@Composable
fun rememberNow(active: Boolean): LocalDateTime {
    var now by remember { mutableStateOf(LocalDateTime.now()) }
    LaunchedEffect(active) {
        if (!active) return@LaunchedEffect
        while (true) {
            now = LocalDateTime.now()
            delay(millisToNextMinute(now.toLocalTime()))
        }
    }
    return now
}

@Composable
private fun TabBar(selected: Tab, accent: Color, onSelect: (Tab) -> Unit) {
    Box(Modifier.fillMaxWidth().height(1.dp).background(Ink.Hairline))
    Row(Modifier.fillMaxWidth().height(64.dp)) {
        Tab.entries.forEach { t ->
            val isSelected = t == selected
            Column(
                Modifier.weight(1f).height(64.dp).selectable(isSelected, role = Role.Tab) { onSelect(t) },
                horizontalAlignment = Alignment.CenterHorizontally,
            ) {
                // Strich oben in der Farbe des laufenden Blocks markiert den aktiven Bereich.
                Box(Modifier.width(24.dp).height(2.dp).background(if (isSelected) accent else Ink.Background))
                Spacer(Modifier.weight(1f))
                // Engere Sperrung als sonst, damit „Kalender“ und „Optionen“ auch bei 5 Tabs auf schmalen Handys passen.
                Text(
                    t.label.uppercase(),
                    style = Type.Label.copy(fontSize = 10.sp, letterSpacing = 0.08.em),
                    color = if (isSelected) Ink.Primary else Ink.Tertiary,
                    maxLines = 1,
                    softWrap = false,
                )
                Spacer(Modifier.weight(1f))
            }
        }
    }
}

/** Umschalter im Quests-Tab: Quests oder Küche (kein sechster Tab, die Leiste bleibt bei fünf). */
@Composable
private fun SubTabs(kitchen: Boolean, onSelect: (Boolean) -> Unit) {
    Row(Modifier.fillMaxWidth().padding(start = 28.dp, end = 28.dp, top = 12.dp)) {
        listOf(false to "Quests", true to "Küche").forEach { (k, label) ->
            Column(Modifier.heightIn(min = 48.dp).selectable(kitchen == k, role = Role.Tab) { onSelect(k) }.padding(end = 28.dp), verticalArrangement = Arrangement.Center) {
                Label(label, color = if (kitchen == k) Ink.Primary else Ink.Tertiary)
                Spacer(Modifier.height(6.dp))
                Box(Modifier.width(24.dp).height(2.dp).background(if (kitchen == k) Ink.Primary else Ink.Background))
            }
        }
    }
}

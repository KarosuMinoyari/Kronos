package de.oscar.tagesplan.ui

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.shape.CircleShape
import de.oscar.tagesplan.logic.BG_MAX_LEVEL
import de.oscar.tagesplan.logic.backgroundLayers
import de.oscar.tagesplan.logic.layerLabel
import de.oscar.tagesplan.logic.previewLevelAfterSwipe
import de.oscar.tagesplan.logic.frameLevelLabel
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.selection.selectable
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.em
import androidx.compose.ui.unit.sp
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.logic.openEvening
import de.oscar.tagesplan.data.BreakfastId
import de.oscar.tagesplan.data.FeatureStore
import de.oscar.tagesplan.data.KitchenStore
import de.oscar.tagesplan.logic.AppTab
import de.oscar.tagesplan.logic.Feature
import de.oscar.tagesplan.logic.keepTab
import de.oscar.tagesplan.logic.visibleTabs
import de.oscar.tagesplan.data.PlanBlock
import de.oscar.tagesplan.data.PlanStore
import de.oscar.tagesplan.data.DailyDay
import de.oscar.tagesplan.data.DailyStore
import de.oscar.tagesplan.data.TodoItem
import de.oscar.tagesplan.data.syncDailyQuests
import de.oscar.tagesplan.logic.TaskPlan
import de.oscar.tagesplan.logic.longQuest
import de.oscar.tagesplan.logic.periodOn
import de.oscar.tagesplan.logic.progressKey
import java.time.LocalDate
import de.oscar.tagesplan.data.QuestStore
import de.oscar.tagesplan.data.ShopCategory
import de.oscar.tagesplan.data.ShopItem
import de.oscar.tagesplan.data.ShopStore
import de.oscar.tagesplan.data.TodoStore
import de.oscar.tagesplan.data.ViewStore
import de.oscar.tagesplan.lock.LockCard
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.logic.QuestSort
import de.oscar.tagesplan.logic.backgroundLevel
import de.oscar.tagesplan.logic.QuestState
import de.oscar.tagesplan.logic.blockQuest
import de.oscar.tagesplan.logic.completeTodo
import de.oscar.tagesplan.logic.dinnerHint
import de.oscar.tagesplan.logic.dinnerOn
import de.oscar.tagesplan.logic.millisToNextMinute
import de.oscar.tagesplan.logic.planStatusAt
import de.oscar.tagesplan.logic.importText
import de.oscar.tagesplan.logic.weekLoadSummary
import de.oscar.tagesplan.update.AutoUpdate
import de.oscar.tagesplan.data.RatingStore
import de.oscar.tagesplan.logic.LockEffect
import de.oscar.tagesplan.logic.ImportNotice
import de.oscar.tagesplan.ui.theme.BlockColors
import de.oscar.tagesplan.logic.planFor
import de.oscar.tagesplan.ui.theme.Ink
import de.oscar.tagesplan.ui.theme.Type
import kotlinx.coroutines.delay
import java.time.LocalDateTime

/** Untere Leiste ([AppTab], seit 1.45.0 einzeln abschaltbar). Optionen ist seit 1.15.0 kein Tab mehr (Zahnrad oben links). */
private val AppTab.label get() = when (this) {
    AppTab.Heute -> "Heute"
    AppTab.Kalender -> "Kalender"
    AppTab.Quests -> "Quests"
    AppTab.Kueche -> "Küche"
    AppTab.Shop -> "Shop"
    AppTab.Karte -> "Karte"
}

private val AppTab.icon get() = when (this) {
    AppTab.Heute -> LineIcon.Home
    AppTab.Kalender -> LineIcon.Calendar
    AppTab.Quests -> LineIcon.Scroll
    AppTab.Kueche -> LineIcon.Kitchen
    AppTab.Shop -> LineIcon.Shop
    AppTab.Karte -> LineIcon.Map
}

/**
 * Rahmen der App: feste Kopfzeile (Zahnrad links, Guthaben rechts), Inhalt, Leiste unten, darüber fliegende Münzen.
 * @param active nur solange true, läuft die Uhr – genau zum Minutenwechsel.
 */
@Composable
fun KronosApp(
    active: Boolean,
    questStore: QuestStore,
    planStore: PlanStore,
    shopStore: ShopStore,
    notice: ImportNotice? = null,
    onNoticeDone: () -> Unit = {},
    imported: Int = 0,
) {
    val context = LocalContext.current
    val now = rememberNow(active)
    var tab by rememberSaveable { mutableStateOf(AppTab.Heute) }
    var settings by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // Funktionen (Optionen → Funktionen). Die Karte lässt sich auch unter Optionen → Sperrbildschirm schalten: beim Seitenwechsel neu lesen.
    val featureStore = remember { FeatureStore(context) }
    var features by remember { mutableStateOf(featureStore.load()) }
    LaunchedEffect(settings, active) { features = featureStore.load() }
    // Abgeschalteter Tab → Heute; Seite einer abgeschalteten Funktion → Kacheln.
    LaunchedEffect(features) { tab = keepTab(tab, features) }
    LaunchedEffect(settings, features) { if (settings?.feature?.let(features::isOn) == false) settings = SettingsPage.Home }
    // Recap-Benachrichtigung angetippt: zur Küche, sie öffnet das Recap (ohne Küche verworfen).
    LaunchedEffect(RecapRequest.pending) {
        if (RecapRequest.pending) {
            if (features.isOn(Feature.Kitchen)) {
                tab = AppTab.Kueche
                settings = null
            } else RecapRequest.pending = false
        }
    }
    // Beim Start entfernte Shop-Artikel erstatten (idempotent, danach gespeichert).
    val start = remember {
        shopStore.load().withoutRetired(questStore.load()).also { (s, q) ->
            shopStore.save(s)
            questStore.save(q)
        }
    }
    var quests by remember { mutableStateOf(start.second) }
    var plan by remember { mutableStateOf(planStore.load()) }
    var week by remember { mutableStateOf(planStore.week()) }
    // Import über das Teilen-Menü hat den Wochenplan geändert: neu laden.
    LaunchedEffect(imported) { if (imported > 0) week = planStore.week() }
    // Angezeigt wird der Plan des heutigen Wochentags (Vorlage oder Tagesplan, plus Termine); bearbeitet wird immer der Tagesplan.
    // Abend-Wahl des Tages (auch aus der Benachrichtigung): bei jedem Minutentakt und nach einer Wahl neu gelesen.
    var eveningPicked by remember { mutableStateOf(0) }
    val eveningChoice = remember(now, eveningPicked, imported) { planStore.eveningChoice(now.toLocalDate()) }
    val dayPlan = remember(plan, week, now.toLocalDate(), eveningChoice) { week.planFor(plan, now.toLocalDate(), eveningChoice) }
    var shop by remember { mutableStateOf(start.first) }
    var preview by remember { mutableStateOf<ShopItem?>(null) }
    val todoStore = remember { TodoStore(context) }
    var todos by remember { mutableStateOf(todoStore.load()) }
    // Import über das Teilen-Menü kann auch Aufgaben gebracht haben.
    LaunchedEffect(imported) { if (imported > 0) todos = todoStore.load() }
    val view = remember { ViewStore(context) }
    val todoUi = remember { TodoUi(view.todoSort) }
    var questSort by remember { mutableStateOf(view.questSort) }
    val kitchenStore = remember { KitchenStore(context) }
    var kitchenVersion by remember { mutableIntStateOf(0) }
    // Gericht für heute und Einkaufs-Eintrag (knappe Standardsachen) erscheinen im Tagesplan am Koch-Block.
    val cookHint = remember(kitchenVersion, now.toLocalDate()) {
        de.oscar.tagesplan.logic.kitchenHint(dinnerOn(kitchenStore.dinner, kitchenStore.dishes, now.toLocalDate()), de.oscar.tagesplan.logic.restockList(kitchenStore.pantry))
    }
    val meals = remember { mealUiOf(context.componentActivity()!!).also { it.onChanged = { quests = questStore.load(); kitchenVersion++ } } }
    val scope = rememberCoroutineScope()
    val fx = remember { CoinFx(scope) }
    fx.motion = active && shop.motion
    fx.fps = shop.fps
    fx.actual = quests.points
    // Wecker (eigene Activity) kann Punkte gutgeschrieben haben, während die App verdeckt war: beim Zurückkommen neu laden.
    LaunchedEffect(active) { if (active) quests = questStore.load() }
    // Nur mit eingeschaltetem Schalter, höchstens einmal pro App-Start; Fehler bleiben still (Hinweis nur in Optionen → App).
    LaunchedEffect(Unit) { AutoUpdate.runOnce(context) }
    // Tages-Rating: beim Öffnen und beim Tageswechsel alle offenen Tage bis gestern bewerten (auch rückwirkend).
    val ratingStore = remember { RatingStore(context) }
    var streak by remember { mutableStateOf(ratingStore.streak) }
    var lastRating by remember { mutableStateOf(ratingStore.last) }
    var ratingHistory by remember { mutableStateOf(ratingStore.history()) }
    LaunchedEffect(active, now.toLocalDate()) {
        if (!active) return@LaunchedEffect
        ratingStore.catchUp(now.toLocalDate())
        streak = ratingStore.streak
        lastRating = ratingStore.last
        ratingHistory = ratingStore.history()
    }
    var updateHidden by rememberSaveable { mutableStateOf(false) }
    // Eine Stelle für alle Planänderungen (Baukasten, Editor in Optionen): speichern, Karte und Benachrichtigung sofort neu. null = Standard.
    val changePlan: (List<PlanBlock>?) -> Unit = { changed ->
        if (changed == null) planStore.reset() else planStore.save(changed)
        plan = planStore.load()
        LockCardService.refresh(context)
        Alarm.sync(context) // Weckzeit folgt dem Plan
    }
    val accent = planStatusAt(now.toLocalTime(), dayPlan).current.color
    val doneToday = quests.doneOn(now.toLocalDate())
    val settledDone = rememberSettled(doneToday, fx.motion)
    // Datum frisch holen: die Uhr steht still, solange die App im Hintergrund war.
    val toggleQuest = { q: de.oscar.tagesplan.data.Quest ->
        quests = quests.toggle(q, LocalDateTime.now().toLocalDate())
        questStore.save(quests)
    }
    // Tagesquests (seit 1.46.0): beim Öffnen gezogen; automatische Quests und Bonus folgen jeder Änderung.
    val dailyStore = remember { DailyStore(context) }
    var daily by remember { mutableStateOf<DailyDay?>(null) }
    var progress by remember { mutableStateOf(todoStore.progress) }
    var seasonSeen by remember { mutableIntStateOf(questStore.seasonSeen) }
    val questsOn = features.isOn(Feature.Quests)
    LaunchedEffect(active, now.toLocalDate(), questsOn, dayPlan) {
        daily = if (active && questsOn) dailyStore.day(now.toLocalDate(), dayPlan) else null
    }
    LaunchedEffect(quests, daily, progress, active) {
        if (active && daily != null) quests = syncDailyQuests(context, LocalDate.now(), dayPlan, quests)
    }
    // Ein Schritt einer längeren Aufgabe; beim letzten gibt es die XP, Zurücknehmen davon zieht sie wieder ab.
    fun stepLong(item: TodoItem, delta: Int) {
        val today = LocalDate.now()
        val period = item.periodOn(today) ?: return
        val span = item.plan as? TaskPlan.Span ?: return
        val key = progressKey(item, period)
        val all = todoStore.progress
        val before = all[key]?.first ?: 0
        val after = (before + delta).coerceIn(0, span.target)
        if (after == before) return
        todoStore.progress = if (after == 0) all - key else all + (key to (after to today))
        progress = todoStore.progress
        val quest = longQuest(item, period)
        if (before < span.target && after == span.target) quests = quests.pay(quest, today)
        if (before == span.target && after < span.target) quests = quests.unpay(quest, today)
        questStore.save(quests)
    }

    BackHandler(enabled = settings != null) { settings = if (settings == SettingsPage.Home) null else SettingsPage.Home }

    CompositionLocalProvider(LocalCoinFx provides fx) {
        Box(Modifier.fillMaxSize().onGloballyPositioned { fx.root = it }) {
            Column(Modifier.fillMaxSize().background(Ink.Background).safeDrawingPadding()) {
                TopBar(
                    settings = settings,
                    fx = fx,
                    onGear = { settings = if (settings == null) SettingsPage.Home else null },
                    onBack = { settings = if (settings == SettingsPage.Home) null else SettingsPage.Home },
                )
                notice?.let { NoticeBanner(it, onNoticeDone) }
                AutoUpdate.found?.takeIf { !updateHidden && settings != SettingsPage.App }?.let { release ->
                    UpdateBanner(release.tag, onOpen = { settings = SettingsPage.App }, onHide = { updateHidden = true })
                }
                Box(Modifier.weight(1f)) {
                    val page = settings
                    if (page != null) {
                        SettingsScreen(
                            page = page,
                            onOpen = { settings = it },
                            active = active,
                            plan = plan,
                            onPlanChange = changePlan,
                            week = week,
                            onImportWeek = { json ->
                                importText(
                                    json, hadWeek = week != null, importWeek = planStore::importWeek,
                                    importTasks = { items -> todoStore.merge(items).also { todos = todoStore.load() } },
                                    weekSummary = ::weekLoadSummary,
                                ).also {
                                    if (!it.error) {
                                        week = planStore.week()
                                        LockCardService.refresh(context)
                                        Alarm.sync(context) // Block-Wecker des neuen Wochenplans ersetzen die alten
                                        de.oscar.tagesplan.alarm.EveningReminder.sync(context)
                                    }
                                }
                            },
                            onClearWeek = {
                                planStore.clearWeek()
                                week = null
                                LockCardService.refresh(context)
                                Alarm.sync(context)
                                de.oscar.tagesplan.alarm.EveningReminder.sync(context)
                            },
                            onRemoveDate = { key ->
                                if (key == null) planStore.removeAllDates() else planStore.removeDate(key)
                                week = planStore.week()
                                LockCardService.refresh(context)
                                Alarm.sync(context)
                                de.oscar.tagesplan.alarm.EveningReminder.sync(context)
                            },
                            points = quests.points,
                            streak = streak.count,
                            onUpgradeEffect = { effect ->
                                shop.upgrade(effect, quests, LocalDateTime.now().toLocalDate())?.let { (s, q) ->
                                    shop = s
                                    quests = q
                                    shopStore.save(s)
                                    questStore.save(q)
                                }
                            },
                            shop = shop,
                            onShopChange = {
                                shop = it
                                shopStore.save(it)
                            },
                            questsDown = questSort == QuestSort.Open,
                            onQuestsDown = { down ->
                                questSort = if (down) QuestSort.Open else QuestSort.Standard
                                view.questSort = questSort
                            },
                            todos = todos,
                            onTodosChange = {
                                todos = it
                                todoStore.save(it)
                            },
                            onPreview = { preview = it },
                            onUpgradeFrame = { item ->
                                shop.upgradeFrame(item, quests)?.let { (s, q) ->
                                    shop = s
                                    quests = q
                                    shopStore.save(s)
                                    questStore.save(q)
                                }
                            },
                            onResetPoints = {
                                // Nur die Punkte (Währung); XP, Rang und Saison bleiben.
                                quests = quests.copy(points = 0)
                                questStore.save(quests)
                            },
                            features = features,
                            onFeature = { f, on ->
                                featureStore.set(f, on)
                                features = featureStore.load()
                            },
                        )
                    } else when (tab) {
                        AppTab.Heute -> StartScreen(
                            now = now.toLocalTime(),
                            plan = dayPlan,
                            doneToday = doneToday,
                            onToggleBlock = { block -> toggleQuest(blockQuest(block)) },
                            backgroundId = shop.backgroundItem.id.takeIf { shop.backgroundOn },
                            backgroundLevel = backgroundLevel(streak.count),
                            animate = active && shop.motion,
                            fps = shop.fps,
                            cookHint = cookHint.takeIf { features.isOn(Feature.Kitchen) },
                            meals = meals.takeIf { features.isOn(Feature.Kitchen) }, // ohne Küche kein leerer Platz
                            today = now,
                            evening = week.openEvening(now.toLocalDate(), now.toLocalTime()),
                            eveningChoice = eveningChoice,
                            onEvening = { name ->
                                de.oscar.tagesplan.alarm.EveningReminder.choose(context, now.toLocalDate(), name)
                                eveningPicked++
                            },
                        )
                        AppTab.Kalender -> CalendarScreen(
                            now, plan, dayPlan, onPlanChange = changePlan,
                            cookHint = cookHint.takeIf { features.isOn(Feature.Kitchen) },
                            dayNote = week?.dateEntry(now.toLocalDate())?.note,
                            // Andere Tage: Plan des Datums mit seiner Abend-Wahl (ohne Wahl der Standard), Notiz aus „daten“.
                            planOn = remember(plan, week, eveningPicked) { { d: LocalDate -> week.planFor(plan, d, planStore.eveningChoice(d)) } },
                            noteOn = remember(week) { { d: LocalDate -> week?.dateEntry(d)?.note } },
                        )
                        AppTab.Quests -> QuestsScreen(
                            quests = quests,
                            daily = daily,
                            settledDone = settledDone,
                            onToggle = toggleQuest,
                            onReroll = { i -> dailyStore.reroll(LocalDate.now(), dayPlan, i)?.let { daily = it } },
                            sort = questSort,
                            onSort = { questSort = it; view.questSort = it },
                            morningSummary = AlarmStore(context).let { s -> s.summary.takeIf { s.scoredOn == now.toLocalDate() } },
                            rating = lastRating,
                            streak = streak.count,
                            ratings = ratingHistory,
                            today = now.toLocalDate(),
                            seasons = questStore.seasons(),
                            seasonSeen = seasonSeen,
                            onSeasonSeen = { questStore.seasonSeen = it; seasonSeen = it },
                        ) {
                            todoSection(
                                ui = todoUi,
                                todos = todos,
                                quests = quests,
                                today = now.toLocalDate(),
                                settledDone = settledDone,
                                progress = progress,
                                onLongStep = ::stepLong,
                                onToggleTodo = { item ->
                                    quests = completeTodo(quests, item, LocalDateTime.now().toLocalDate())
                                    questStore.save(quests)
                                    if (item.id == BreakfastId) Alarm.sync(context) // Frühstück beendet bzw. erlaubt wieder die Wiederholungen
                                },
                                onTodosChange = {
                                    todos = it
                                    todoStore.save(it)
                                    progress = todoStore.progress
                                },
                                onSort = { todoUi.sort = it; view.todoSort = it },
                            )
                        }
                        AppTab.Kueche -> KitchenScreen(now.toLocalDate(), active = active, motion = active && shop.motion, onChange = { kitchenVersion++ })
                        AppTab.Shop -> ShopScreen(quests.points, shop, streak.count, onPreview = { preview = it }) { item ->
                            shop.buy(item, quests)?.let { (s, q) ->
                                shop = s
                                quests = q
                                shopStore.save(s)
                                questStore.save(q)
                            }
                        }
                        AppTab.Karte -> MapScreen(active = active, onSettings = { settings = SettingsPage.Map })
                    }
                }
                TabBar(visibleTabs(features), tab.takeIf { settings == null }, accent) {
                    settings = null
                    tab = it
                }
            }

            CoinLayer(fx)

            // Essens- und Snack-Eingabe von Heute (auf der Sperrbildschirm-Karte hängt sie an der Karte).
            MealSheet(meals)

            // Vollbild-Vorschau eines Rahmens (Long-Press im Shop): wie die Sperrbildschirm-Karte, Bewegung immer an, kostenlos.
            preview?.let { item ->
                val close = { preview = null }
                BackHandler(onBack = close)
                // Hintergründe und Rahmen: Wischen blättert durch die Stufen 1–3 (nur Ansicht, die echte Stufe bleibt).
                val isBackground = item.category == ShopCategory.Background
                val isFrame = item.category == ShopCategory.Frame
                var shownLevel by remember(item) { mutableIntStateOf(if (isFrame) shop.frameLevelOf(item.id) else backgroundLevel(streak.count)) }
                Box(Modifier.fillMaxSize().pointerInput(item) { detectTapGestures { close() } }) {
                    // Rahmen: diesen Rahmen in deiner Farbe. Farbe: deinen Rahmen in dieser Farbe. Auch Ungekauftes.
                    // Vorschau zeigt den gedrückten Artikel, alles andere wie gewählt. Hintergrund in der Vorschau immer sichtbar.
                    val frameId = if (item.category == ShopCategory.Frame) item.id else shop.frameItem.id
                    val paint = cardPaint(if (item.category == ShopCategory.Color) item.id else shop.colorItem.id)
                    val backgroundId = if (item.category == ShopCategory.Background) item.id else shop.backgroundItem.id.takeIf { shop.backgroundOn }
                    val effect = LockEffect.of(item.id) ?: shop.activeEffect(now.toLocalDate())
                    LockCard(
                        now, dayPlan, frameId, paint, motion = active, fps = shop.fps, backgroundId = backgroundId, backgroundLevel = if (isBackground) shownLevel else backgroundLevel(streak.count), frameLevel = if (isFrame) shownLevel else shop.frameLevelOf(frameId), onDismiss = close,
                        effect = effect, effectLevel = effect?.let(shop::effectLevelOf) ?: 1,
                    ) {
                        Column {
                            if (isBackground) LevelDots(shownLevel, layerLabel(shownLevel, backgroundLayers(shownLevel)))
                            if (isFrame) LevelDots(shownLevel, frameLevelLabel(shownLevel))
                            Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                                Label("Vorschau")
                                Spacer(Modifier.width(10.dp))
                                Label(item.name, color = Ink.Secondary)
                                Spacer(Modifier.weight(1f))
                                Text(if (item.price == 0) "GRATIS" else "${item.price} P", style = Type.Clock, color = Ink.Secondary)
                            }
                        }
                    }
                    // Liegt über der Karte, damit deren Wegwischen nicht greift: Wischen = Stufe, Tippen = schließen.
                    if (isBackground || isFrame) Box(
                        Modifier.fillMaxSize()
                            .pointerInput(item) {
                                var drag = 0f
                                detectHorizontalDragGestures(
                                    onDragStart = { drag = 0f },
                                    onDragEnd = { shownLevel = previewLevelAfterSwipe(shownLevel, drag / density) },
                                ) { _, amount -> drag += amount }
                            }
                            .pointerInput(item) { detectTapGestures { close() } },
                    )
                }
            }
        }
    }
}

/** Kurze Meldung nach einem Import über das Teilen-Menü; verschwindet nach einigen Sekunden oder mit ×. */
@Composable
private fun NoticeBanner(notice: ImportNotice, onDone: () -> Unit) {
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

/** Schmale Zeile unter der Kopfzeile: neue Version gefunden. Antippen öffnet Optionen → App (Hinweise, Download), × blendet aus. */
@Composable
private fun UpdateBanner(tag: String, onOpen: () -> Unit, onHide: () -> Unit) {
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

/** Kopfzeile auf allen Hauptbildschirmen: Zahnrad (bzw. Zurück in den Optionen) links, Guthaben rechts. Scrollt nicht mit. */
@Composable
private fun TopBar(settings: SettingsPage?, fx: CoinFx, onGear: () -> Unit, onBack: () -> Unit) {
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

/** Leiste unten: Linien-Icon über kurzer Beschriftung; [selected] null = gerade Optionen offen (nichts markiert). */
@Composable
private fun TabBar(tabs: List<AppTab>, selected: AppTab?, accent: Color, onSelect: (AppTab) -> Unit) {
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

/** Seitenanzeige der Stufen-Vorschau: ein Punkt je Stufe, darunter Stufe und Schichtzahl. */
@Composable
private fun LevelDots(level: Int, label: String) {
    Column(Modifier.fillMaxWidth().padding(bottom = 10.dp), horizontalAlignment = Alignment.CenterHorizontally) {
        Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
            (1..BG_MAX_LEVEL).forEach { Box(Modifier.size(6.dp).background(if (it == level) Ink.Primary else Ink.Track, CircleShape)) }
        }
        Spacer(Modifier.height(6.dp))
        Label("$label · wischen", color = Ink.Secondary)
    }
}

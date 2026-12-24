/*
 * App-Rahmen: verbindet die Tabs, hält den gemeinsamen Zustand.
 */
package de.oscar.tagesplan.app

import de.oscar.tagesplan.tagesplan.logik.ShareImport.weekLoadSummary
import de.oscar.tagesplan.tagesplan.logik.ShareImport.importText
import de.oscar.tagesplan.global.logik.DailyRules.syncDaily
import de.oscar.tagesplan.global.daten.DailyStore
import de.oscar.tagesplan.global.daten.DailyDay
import java.time.LocalDate
import de.oscar.tagesplan.global.daten.TodoItem
import de.oscar.tagesplan.global.logik.TaskRules.stepLong
import de.oscar.tagesplan.global.logik.Feature
import de.oscar.tagesplan.global.daten.FeatureStore
import androidx.activity.compose.BackHandler
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawingPadding
import androidx.compose.foundation.layout.width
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
import androidx.compose.ui.unit.dp
import de.oscar.tagesplan.alarm.Alarm
import de.oscar.tagesplan.alarm.AlarmStore
import de.oscar.tagesplan.global.logik.WakeRules
import de.oscar.tagesplan.alarm.EveningReminder
import de.oscar.tagesplan.einstellungen.daten.AutoUpdate
import de.oscar.tagesplan.einstellungen.ui.SettingsPage
import de.oscar.tagesplan.einstellungen.ui.SettingsScreen
import de.oscar.tagesplan.global.daten.BreakfastId
import de.oscar.tagesplan.global.daten.PlanBlock
import de.oscar.tagesplan.global.daten.PlanStore
import de.oscar.tagesplan.global.daten.Quest
import de.oscar.tagesplan.global.daten.QuestStore
import de.oscar.tagesplan.global.daten.RatingStore
import de.oscar.tagesplan.global.daten.ShopCategory
import de.oscar.tagesplan.global.daten.ShopItem
import de.oscar.tagesplan.global.daten.ShopStore
import de.oscar.tagesplan.global.daten.TodoStore
import de.oscar.tagesplan.global.daten.ViewStore
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLayers
import de.oscar.tagesplan.global.logik.Backdrops.backgroundLevel
import de.oscar.tagesplan.global.logik.Backdrops.previewLevelAfterSwipe
import de.oscar.tagesplan.global.logik.FrameLevels.frameLevelLabel
import de.oscar.tagesplan.global.logik.LockEffect
import de.oscar.tagesplan.global.logik.LockEffects.layerLabel
import de.oscar.tagesplan.global.logik.PlanClock.planStatusAt
import de.oscar.tagesplan.global.logik.QuestRules.blockQuest
import de.oscar.tagesplan.global.logik.QuestSort
import de.oscar.tagesplan.global.logik.TodoRules.completeTodo
import de.oscar.tagesplan.global.logik.WeekRules.openEvening
import de.oscar.tagesplan.global.logik.WeekRules.planFor
import de.oscar.tagesplan.global.ui.Label
import de.oscar.tagesplan.global.ui.cardPaint
import de.oscar.tagesplan.global.ui.rememberNow
import de.oscar.tagesplan.global.ui.rememberSettled
import de.oscar.tagesplan.global.ui.theme.Ink
import de.oscar.tagesplan.global.ui.theme.Type
import de.oscar.tagesplan.kueche.daten.KitchenStore
import de.oscar.tagesplan.kueche.logik.Dishes.dinnerOn
import de.oscar.tagesplan.kueche.logik.Dishes.kitchenHint
import de.oscar.tagesplan.kueche.logik.Pantry.restockList
import de.oscar.tagesplan.kueche.ui.KitchenScreen
import de.oscar.tagesplan.kueche.ui.MealCheck
import de.oscar.tagesplan.kueche.ui.MealSheet
import de.oscar.tagesplan.kueche.ui.RecapRequest
import de.oscar.tagesplan.kueche.ui.componentActivity
import de.oscar.tagesplan.kueche.ui.mealUiOf
import de.oscar.tagesplan.lock.LockCard
import de.oscar.tagesplan.lock.LockCardService
import de.oscar.tagesplan.quests.ui.CoinFx
import de.oscar.tagesplan.quests.ui.CoinLayer
import de.oscar.tagesplan.quests.ui.LocalCoinFx
import de.oscar.tagesplan.quests.ui.QuestsScreen
import de.oscar.tagesplan.quests.ui.TodoUi
import de.oscar.tagesplan.quests.ui.todoSection
import de.oscar.tagesplan.shop.ui.ShopScreen
import de.oscar.tagesplan.tagesplan.logik.ImportNotice
import de.oscar.tagesplan.tagesplan.ui.CalendarScreen
import de.oscar.tagesplan.tagesplan.ui.StartScreen
import de.oscar.tagesplan.tagesplan.ui.WakeWheel
import java.time.LocalDateTime

/**
 * Rahmen der App: feste Kopfzeile (Zahnrad links, Guthaben rechts), Inhalt, Leiste unten, darüber fliegende Münzen.
 * @param active nur solange true, läuft die Uhr – genau zum Minutenwechsel.
 *
 * @param questStore Speicher für Punkte und Quests
 * @param planStore Speicher für den Tagesplan
 * @param shopStore Speicher für Käufe
 * @param notice anzuzeigende Meldung
 * @param onNoticeDone wird aufgerufen, wenn die Meldung verschwindet
 * @param imported Zähler, der bei jedem Import steigt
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
    // Gewählter Tab der unteren Leiste
    var tab by rememberSaveable { mutableStateOf(Tab.Heute) }
    // Offene Optionen-Seite; null = Optionen geschlossen
    var settings by rememberSaveable { mutableStateOf<SettingsPage?>(null) }
    // Die Karte lässt sich auch unter Optionen → Sperrbildschirm schalten: beim Seitenwechsel neu lesen.
    val featureStore = remember { FeatureStore(context) }
    // Stand der Funktions-Schalter
    var features by remember { mutableStateOf(featureStore.load()) }
    LaunchedEffect(settings, active) { features = featureStore.load() }
    // Abgeschalteter Tab → Heute; Seite einer abgeschalteten Funktion → Kacheln.
    LaunchedEffect(features) { tab = keepTab(tab, features) }
    LaunchedEffect(settings, features) { if (settings?.feature?.let(features::isOn) == false) settings = SettingsPage.Home }
    // Recap-Benachrichtigung angetippt: zur Küche, sie öffnet das Recap (ohne Küche verworfen).
    LaunchedEffect(RecapRequest.pending) {
        if (RecapRequest.pending) {
            if (features.isOn(Feature.Kitchen)) {
                tab = Tab.Kueche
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
    // Punkte, XP und erledigte Quests
    var quests by remember { mutableStateOf(start.second) }
    // Tagesplan (ohne Termine)
    var plan by remember { mutableStateOf(planStore.load()) }
    // Wochenplan aus der Datei; null = keiner
    var week by remember { mutableStateOf(planStore.week()) }
    // Import über das Teilen-Menü hat den Wochenplan geändert: neu laden.
    LaunchedEffect(imported) {
        if (imported > 0) {
            week = planStore.week()
        }
    }
    // Angezeigt wird der Plan des heutigen Wochentags (Vorlage oder Tagesplan, plus Termine); bearbeitet wird immer der Tagesplan.
    // Abend-Wahl des Tages (auch aus der Benachrichtigung): bei jedem Minutentakt und nach einer Wahl neu gelesen.
    var eveningPicked by remember { mutableStateOf(0) }
    val eveningChoice = remember(now, eveningPicked, imported) { planStore.eveningChoice(now.toLocalDate()) }
    val dayPlan = remember(plan, week, now.toLocalDate(), eveningChoice) { week.planFor(plan, now.toLocalDate(), eveningChoice) }
    // Käufe und Gestaltung der Karte
    var shop by remember { mutableStateOf(start.first) }
    // Artikel in der Vollbild-Vorschau; null = keine
    var preview by remember { mutableStateOf<ShopItem?>(null) }
    val todoStore = remember { TodoStore(context) }
    // Eigene Aufgaben
    var todos by remember { mutableStateOf(todoStore.load()) }
    // Ein Import über das Teilen-Menü kann auch Aufgaben gebracht haben.
    LaunchedEffect(imported) { if (imported > 0) todos = todoStore.load() }
    val view = remember { ViewStore(context) }
    val todoUi = remember { TodoUi(view.todoSort) }
    // Sortierung der Tagesquests
    var questSort by remember { mutableStateOf(view.questSort) }
    val kitchenStore = remember { KitchenStore(context) }
    var kitchenVersion by remember { mutableIntStateOf(0) }
    // Gericht für heute und Einkaufs-Eintrag (knappe Standardsachen) erscheinen im Tagesplan am Koch-Block.
    val cookHint = remember(kitchenVersion, now.toLocalDate()) {
        kitchenHint(dinnerOn(kitchenStore.dinner, kitchenStore.dishes, now.toLocalDate()), restockList(kitchenStore.pantry))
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
    // Aktueller Streak in Tagen
    var streak by remember { mutableStateOf(ratingStore.streak) }
    // Zuletzt bewerteter Tag
    var lastRating by remember { mutableStateOf(ratingStore.last) }
    // Tagespunkte je Datum für Kalender und Graph
    var ratingHistory by remember { mutableStateOf(ratingStore.history()) }
    LaunchedEffect(active, now.toLocalDate()) {
        if (!active) return@LaunchedEffect
        ratingStore.catchUp(now.toLocalDate())
        streak = ratingStore.streak
        lastRating = ratingStore.last
        ratingHistory = ratingStore.history()
    }
    // true = Update-Zeile mit × ausgeblendet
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
    val toggleQuest = { q: Quest ->
        quests = quests.toggle(q, LocalDateTime.now().toLocalDate())
        questStore.save(quests)
    }

    // Ein Schritt einer längeren Aufgabe; Regeln (Gutschrift beim letzten) in TaskRules.stepLong.
    var progress by remember { mutableStateOf(todoStore.progress) }
    var seasonSeen by remember { mutableIntStateOf(questStore.seasonSeen) }
    val longStep = { item: TodoItem, delta: Int ->
        stepLong(item, delta, quests, todoStore.progress, LocalDate.now())?.let {
            todoStore.progress = it.progress
            progress = todoStore.progress
            quests = it.quests
            questStore.save(quests)
        }
        Unit
    }

    // Tagesquests: beim Öffnen gezogen; automatische Quests und Bonus folgen jeder Änderung am Stand.
    val dailyStore = remember { DailyStore(context) }
    // Tagesquests von heute; null = noch nicht gezogen
    var daily by remember { mutableStateOf<DailyDay?>(null) }
    val questsOn = features.isOn(Feature.Quests)
    LaunchedEffect(active, now.toLocalDate(), questsOn, dayPlan) {
        daily = if (active && questsOn) dailyStore.day(now.toLocalDate(), availableNeeds(context, now.toLocalDate(), dayPlan)) else null
    }
    LaunchedEffect(quests, daily, progress, active) {
        val day = daily?.takeIf { active && it.date == LocalDate.now() } ?: return@LaunchedEffect
        val next = syncDaily(quests, day.date, day.quests, dayFacts(context, quests, day.date, dayPlan))
        if (next != quests) {
            quests = next
            questStore.save(next)
        }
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
                                        EveningReminder.sync(context)
                                    }
                                }
                            },
                            onClearWeek = {
                                planStore.clearWeek()
                                week = null
                                LockCardService.refresh(context)
                                Alarm.sync(context)
                                EveningReminder.sync(context)
                            },
                            onRemoveDate = { key ->
                                if (key == null) planStore.removeAllDates() else planStore.removeDate(key)
                                week = planStore.week()
                                LockCardService.refresh(context)
                                Alarm.sync(context)
                                EveningReminder.sync(context)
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
                                switchFeature(context, f, on)
                                features = featureStore.load()
                            },
                        )
                    } else when (tab) {
                        Tab.Heute -> StartScreen(
                            now = now.toLocalTime(),
                            plan = dayPlan,
                            doneToday = doneToday,
                            onToggleBlock = { block -> toggleQuest(blockQuest(block)) },
                            backgroundId = shop.backgroundItem.id.takeIf { shop.backgroundOn },
                            backgroundLevel = backgroundLevel(streak.count),
                            animate = active && shop.motion,
                            fps = shop.fps,
                            cookHint = cookHint.takeIf { features.isOn(Feature.Kitchen) },
                            // Ohne Küche auch kein leerer Platz.
                            mealSlot = if (features.isOn(Feature.Kitchen)) ({ MealCheck(meals, now, dayPlan, active && shop.motion, snackList = true) }) else null,
                            evening = week.openEvening(now.toLocalDate(), now.toLocalTime()),
                            eveningChoice = eveningChoice,
                            onEvening = { name ->
                                EveningReminder.choose(context, now.toLocalDate(), name)
                                eveningPicked++
                            },
                            // Abends bis zur Weckzeit: Weckzeit nur für morgen umstellen (Standard gilt danach wieder).
                            wakeSlot = if (AlarmStore(context).wakeActive && WakeRules.wheelVisible(dayPlan, now.toLocalTime())) ({ WakeWheel(planStatusAt(now.toLocalTime(), dayPlan).current.color) }) else null,
                        )
                        Tab.Kalender -> CalendarScreen(now, plan, dayPlan, onPlanChange = changePlan, cookHint = cookHint.takeIf { features.isOn(Feature.Kitchen) }, dayNote = week?.dateEntry(now.toLocalDate())?.note,
                            // Andere Tage: Plan des Datums mit seiner Abend-Wahl, Notiz aus „daten“.
                            planOn = remember(plan, week, eveningPicked) { { d: LocalDate -> week.planFor(plan, d, planStore.eveningChoice(d)) } },
                            noteOn = remember(week) { { d: LocalDate -> week?.dateEntry(d)?.note } },
                        )
                        Tab.Quests -> QuestsScreen(
                            quests = quests,
                            settledDone = settledDone,
                            onToggle = toggleQuest,
                            daily = daily,
                            onReroll = { i ->
                                val today = LocalDate.now()
                                dailyStore.reroll(today, availableNeeds(context, today, dayPlan), i)?.let { daily = it }
                            },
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
                                onLongStep = longStep,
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
                        Tab.Kueche -> KitchenScreen(now.toLocalDate(), active = active, motion = active && shop.motion, onChange = { kitchenVersion++ })
                        Tab.Shop -> ShopScreen(quests.points, shop, streak.count, onPreview = { preview = it }) { item ->
                            shop.buy(item, quests)?.let { (s, q) ->
                                shop = s
                                quests = q
                                shopStore.save(s)
                                questStore.save(q)
                            }
                        }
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

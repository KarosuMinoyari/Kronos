# Kronos – Grundregeln

- Android-App **Kronos** (Tagesplaner) für Oscar (Kotlin, Jetpack Compose, Material 3). App-Name überall „Kronos“; Paketname/Application-ID bleibt `de.oscar.tagesplan` (nie ändern, sonst gehen Updates nicht mehr). „Tagesplan“ heißt nur noch der Tagesablauf selbst.
- Läuft lokal auf dem Handy: keine KI, keine Abos, kein eigener Server, keine Kosten. Einzige Ausnahme (seit 1.9.0, von Oscar gewünscht): INTERNET nur für die Update-Suche auf Knopfdruck bei der GitHub API (privates Repo, Token des Nutzers, verschlüsselt nur auf dem Handy). Keine Hintergrundabfragen, keine weiteren Netzzugriffe. Bildschirm an/aus wird seit 1.11.0 nur als Zeitpunkt lokal gespeichert (Schlaf-Wertung, nur bei eingeschaltetem Wecker, 36 h).
- Neue Funktionen nur auf ausdrücklichen Wunsch.
- **App-Zusammenfassung unten immer sofort aktualisieren**, wenn neue Ideen oder Änderungen besprochen oder gebaut werden, damit jede neue Sitzung den Stand kennt.
- **Version (MAJOR.MINOR.PATCH)** steht nur in `version.properties` (Projektwurzel). Nach jedem Auftrag selbst entscheiden und im selben Commit erhöhen:
  - MAJOR: die App ändert sich grundlegend.
  - MINOR: wichtige neue Funktion oder neuer Tab (PATCH auf 0).
  - PATCH: Bugfix oder kleine Designänderung.
  - Reine Doku-/Workflow-Änderungen ohne Wirkung auf die App: Version bleibt.
  - versionCode = MAJOR·10000 + MINOR·100 + PATCH (in `app/build.gradle.kts` berechnet, jede Stelle 0–99). Aktuell: 1.11.1.

## Bauen

- Kein Gradle-Wrapper im Repo. Lokal: Android SDK unter `%LOCALAPPDATA%\Android\Sdk` (ANDROID_HOME), Gradle unter `%LOCALAPPDATA%\gradle\gradle-8.14.3\bin\gradle.bat`. Bauen und testen: `gradle.bat assembleDebug testDebugUnitTest`.
- GitHub Actions (`.github/workflows/build.yml`, Gradle 8.14.3) baut (Workflow „Kronos Build“) bei jedem Push das Artifact `kronos-debug`, auf `main` zusätzlich bei jedem Push ein neues GitHub Release `v<Version>` (Titel z. B. „v1.4.0 - Kronos“, als „Latest“ markiert) mit `kronos-<Version>.apk` und zusätzlich `kronos-debug.apk` (gleiche Datei, für den festen Link). Gibt es das Release zur Version schon, heißt es `v<Version>-build.<Laufnummer>`; nichts wird gelöscht. Feste Download-Adresse der neuesten APK: `https://github.com/KarosuMinoyari/Kronos/releases/latest/download/kronos-debug.apk`. Rechte: `permissions: contents: write`.
- Signatur: fester Debug-Schlüssel `app/debug.keystore` (im Repo, Passwort `android`), damit Updates ohne Deinstallation gehen. Nicht ersetzen, sonst muss Oscar neu installieren.

## Git

- Claude darf selbst `git add`, `commit` und `push` auf `main` ausführen, mit kurzer, klarer Commit-Nachricht.
- Erst committen, wenn der lokale Build (inkl. Tests) läuft.
- Nie Force-Push, nie History umschreiben (kein rebase, amend, reset auf gepushte Commits).
- Nach dem Push Oscar kurz sagen, was drin ist.

## App-Zusammenfassung

**Zweck:** Android-Tagesplaner, der zeigt, was gerade dran ist, wie lange noch, und was danach kommt. Komplett lokal, keine KI, kein Server, keine Kosten.

**Design:** Kühl und technisch, minimalistisch, aber mit echter Gestaltungsarbeit, kein Material-Standardlook (früherer warmer Serif-Look wurde bewusst verworfen). Immer dunkel: fast schwarzer, leicht bläulicher Grund (`Ink`), kühle Grautöne, kräftige Blockfarben (`BlockColors`, 15 Stück seit 1.11.1: Coral, Orange, Yellow, Lime, Spring, Green, Teal, Cyan, Blue, Indigo, Violet, Purple, Magenta, Rose, Red). Schriften: Space Grotesk (Text, Labels in Versalien) und JetBrains Mono (alle Uhrzeiten und Zahlen). Eckige Marken statt Kreise, Haarlinien. Sanduhr-Leiste: 15 dp breit (zentrale Konstante `DrainingBarWidth` in `ui/StartScreen.kt`), 10 dp vom linken Rand, 22 dp Abstand zum Text, dunkle Spur, Rest in Blockfarbe, läuft von oben nach unten ab. Lizenzen (OFL) in `licenses/`.

**Aufbau** (`app/src/main/java/de/oscar/tagesplan/`):
- `MainActivity.kt`: Einstieg; Uhr läuft nur, solange die App sichtbar ist.
- `ui/KronosApp.kt`: Rahmen, Navigation unten (Heute, Kalender, Quests, Shop, Optionen), Minutentakt (`rememberNow`), Plan-, Quest- und Shop-Zustand.
- `ui/StartScreen.kt`: Heute. Enthält auch `ActivityTitle` (großer Aktivitätsname, 68 sp, bricht an Wortgrenzen um, schrumpft bis 34 sp statt abzuschneiden), „Erledigt“-Zeilen, Enthält auch `DrainingBar`, `countdown`, `Label`.
- `ui/CalendarScreen.kt`: Zeitleiste des Tages; Zeilenhöhe folgt der Dauer. „Bearbeiten“ öffnet den Baukasten.
- `ui/PlanBuilder.kt`: Baukasten (Drag and Drop): maßstäbliche Zeitleiste 1,6 dp/Min, Palette rechts, Griffe, Papierkorb, Geister-Vorschau, Auto-Scroll, Haptik.
- `ui/QuestsScreen.kt`: Punktestand und Extra-Quests (enthält `PointsHeader`).
- `ui/ShopScreen.kt`: Shop, Artikel nach Kategorie, Kauf mit zweitem Tipp (enthält `FramePreview`).
- `ui/CardPaint.kt`: Rahmenfarben (`CardPaint`: Farbstopps + Akzent, `cardPaint(id)` mit Rückfall auf Cyan, `DefaultCardAccent`).
- `ui/CardFrame.kt`: Kartenrahmen als Modifier `cardFrame` (Canvas-Formen, Verläufe per Ebene + Kreisverlauf um die Kartenmitte eingefärbt und mit dem Glanz gedreht, Schein, Glanz-Komet `sheen`, zeitbasierte Bewegung im gemeinsamen 60-s-Takt, Bildrate 15/30/60 über `ticker` im Display-Takt, Aufbau-Animation).
- `ui/SettingsScreen.kt`: Optionen (Sperrbildschirm, Erlaubnisse, Karte gestalten, Plan-Editor, Punkte zurücksetzen, Update).
- `ui/UpdateSection.kt`: Update-Bereich in den Optionen (Token, Suche, Download, Installation).
- `ui/Backdrop.kt`: gedimmter Hintergrund `Modifier.backdrop(styleId, color, animate, fps)` für Heute, Karte und Vorschauen (Schlicht, Regen, Partikel, Raster, Aurora; höchstens 30 Bilder/s, nur wenn sichtbar und Bewegung an). Nutzt `ticker` aus `ui/CardFrame.kt`.
- `update/TokenStore.kt`: GitHub-Token AES-GCM-verschlüsselt mit Schlüssel im Android Keystore (SharedPreferences „update“ enthält nur den verschlüsselten Text).
- `update/GitHubUpdater.kt`: `releases/latest` und Asset-Download (Accept octet-stream, Weiterleitung ohne Token), Fehlermeldungen, Cache-Aufräumen.
- `logic/Version.kt`: `parseVersion`, `isNewer` (numerisch), `apkAssetName`.
- `ui/theme/Theme.kt`: `Ink`, `BlockColors`, `Type`, `TagesplanTheme`.
- `data/PlanBlock.kt`, `data/DefaultPlan.kt`: Block-Modell, Standard-Tagesplan.
- `data/Palette.kt`: Bausteine des Baukastens (Name, Standarddauer, Farbe; „Eigener Block“ öffnet nach dem Ablegen den Editor).
- `data/PlanStore.kt`: bearbeiteter Plan (SharedPreferences); ohne Eintrag gilt `DefaultPlan`.
- `data/Quests.kt`, `data/QuestStore.kt`: Extra-Quests (ID nie ändern) und gespeicherte Punkte.
- `data/Shop.kt`: Shop-Artikel `ShopItems` (ID nie ändern; Name, Preis, Kategorie Rahmen, Rahmenfarbe oder Hintergrund), `Frames`, `CardColors`, `Backgrounds`, `ShopStore` (gekauft, gewählter Rahmen, Farbe, Hintergrund, Hintergrund an/aus, Bewegung, fps).
- `logic/ShopState.kt`: Kauf (zieht Punkte ab, zu wenig Punkte → kein Kauf), Rahmen- und Farbwahl, Rückfall auf Gratis-Rahmen bzw. Cyan, Erstattung entfernter Artikel.
- `logic/PlanStatus.kt`: aktueller/nächster Block, Restzeit, Fortschritt, Tagessegmente, Formatierung, Minutentakt.
- `logic/PlanEdit.kt`: Baukasten-Logik in Minuten rund um Mitternacht: `snapMinute` (5 Min), `resizeBoundary`, `placeBlock`, `moveBlock`, `removeBlock`, Ergebnis `EditResult.Ok/Rejected`.
- `logic/PlanCodec.kt`: Plan als Text speichern/laden (Felder: Start, Farbe, Name, Hinweis, Punkte; alte Zeilen ohne Punkte bekommen `defaultPointsFor`: Lernen 20), Prüfung (`validatePlan`), Uhrzeit-Eingabe (`parseClock`).
- `logic/QuestState.kt`: Punkte, Abhaken/Rücknahme, Tageswechsel. Auch `blockQuest` (Block als Quest, ID aus Startzeit und Name) und `blocksToConfirm`.
- `logic/FrameTicker.kt`: Bildabstand je Bildrate, `nextTick` (fester Takt ohne Wegdriften, nach Hängern kein Nachholen).
- `logic/SwipeDismiss.kt`: Entscheidung beim Loslassen der Sperrbildschirm-Karte (hinaus links/rechts oder zurück).
- `lock/LockCardService.kt`: Vordergrunddienst (Benachrichtigung, öffnet Karte bei Bildschirm aus, wenn Karte an; läuft auch, wenn nur der Wecker an ist, und protokolliert dann Bildschirm an/aus über `ScreenLog`), `shouldRun`/`sync`, `BootReceiver` (startet Dienst und setzt Wecker neu nach Neustart, Update, geänderter Wecker-Erlaubnis).
- `alarm/Alarm.kt`: `Alarm.sync` (ein Systemwecker per `setAlarmClock`: Weckzeit, Wiederholung oder Probe, was zuerst kommt; ohne Erlaubnis nur ungefähr), `next`, `planRepeat` (alle 10 Min bis Frühstück abgehakt, höchstens 2 h nach der Weckzeit), `wakeUp` (erstes „Aufstehen“ des Morgens: Punkte gutschreiben als Quests `wake` und `sleep`, Zusammenfassung), `AlarmReceiver`.
- `alarm/AlarmService.kt`: Klingeln als Vordergrunddienst: Wecker-Ton (Standard-Weckton) über den Alarm-Kanal, Lautstärke steigt in 1 Min von 5 % auf 100 %, Vibration, Vollbild-Benachrichtigung mit Knopf „Aufstehen“, endet nach 5 Min von selbst (dann Wiederholung). `ringing` als StateFlow.
- `alarm/AlarmActivity.kt`: Vollbild-Wecker über dem Sperrbildschirm (Uhrzeit groß, Knopf „AUFSTEHEN“, warmes Licht von unten), danach Morgen-Wertung; Zurück beendet das Klingeln nicht.
- `alarm/AlarmStore.kt`: Wecker-Zustand (an/aus, Morgen, Wiederholung, Probe, gesetzter Wecker, Wertung) und `ScreenLog` (Bildschirm an/aus als Zeitpunkte, SharedPreferences „screen“).
- `ui/AlarmSection.kt`: Optionen → Wecker (Schalter, nächster Wecker, Probe-Wecker in 1 Minute, Erlaubnisse mit Status, Xiaomi-Hinweis).
- `logic/Wake.kt`: zentrale Konstanten (Grenzen 15/30 Min, Wiederholung 10 Min, Klingeln 5 Min, Grenze 120 Min, Toleranz 60 s, Null bei 60 Min), `nextWakeTime`, `wakePoints`, `lastSleepWindow`, `countedScreenSeconds`, `sleepPoints`, `scoreMorning`, `isAutoScored`. Aufsteh-/Schlafblock am Namensanfang erkannt („Aufstehen …“, „Schlafen …“).
- `data/Todo.kt`, `logic/TodoState.kt`: To-do-Liste (`TodoItem`, `DefaultTodos`, `BreakfastId`, `TodoStore`, `todoQuest`, `completeTodo` mit `TodoProof.Tap/Photo`, Speicherformat).
- `lock/LockCardActivity.kt`: Karte über dem Sperrbildschirm (wegwischbar); `LockCard` ist `internal` und wird auch für die Rahmen-Vorschau im Shop genutzt (Fußzeile austauschbar).
- Tests: `app/src/test/.../logic/`. Schriften: `app/src/main/res/font/`.

**Standard-Tagesplan** (jeden Tag gleich, in Optionen änderbar; seit 1.11.1 neu, 15 Blöcke, jeder mit eigenem Farbton. Ein schon gespeicherter eigener Plan ändert sich dadurch nicht, dafür „Standard wiederherstellen“):
05:45 Aufstehen und Frühstück (Licht an; Wecker, 20 P) · 06:00 Freizeit (früher Daily Rewards; frei, z. B. Petit Planet, max. 15 Min) · 06:15 Vorbereitung (30 Min aufholen, was heute in den Vorlesungen drankommt; 0 P) · 06:45 Fertigmachen · 07:00 Weg zur Uni (40 Min, Abgang 07:00) · 07:40 Puffer (20 Min: Tram fällt aus, zu Fuß zum Bahnhof, Getränk am Coop) · 08:00 Uni (bis 13:00) · 13:00 Mensa · 13:30 Nap (20 Min, Wecker) · 13:50 Lernen (einziger Lernblock, 20 P) · 18:00 Kochen (bis 18:30) · 18:30 Discord und frei · 20:00 Licht dimmen · 21:30 Handy weg · 22:00 Schlafen (bis 05:45, 30 P)

**Fertig:**
- Seit 1.11.0 Wecker (in Optionen → Wecker, Standard aus): klingelt zu Beginn des Blocks „Aufstehen …“ (folgt dem bearbeiteten Plan) über dem Sperrbildschirm mit steigendem Weckton und Vibration. „Aufstehen“ beendet das Klingeln und zählt als aufgestanden; danach klingelt es alle 10 Min wieder, bis Frühstück in der To-do-Liste abgehakt ist (Sicherheitsgrenze 2 h nach der Weckzeit, ohne Antwort endet jedes Klingeln nach 5 Min). Wecker aus = sofort Ruhe. Probe-Wecker in 1 Minute (ohne Punkte). Nach Neustart neu gesetzt. Optionen zeigen Status: Wecker und Erinnerungen, Benachrichtigungen, Vollbild-Benachrichtigungen, Akku ohne Einschränkungen, Wecker-Lautstärke, Xiaomi-Hinweis.
  - Punkte fürs Aufstehen: Punkte des Aufstehen-Blocks (Standard 20) bis 15 Min nach der Weckzeit voll, bis 30 Min halb, danach 0.
  - Schlafzeit-Wertung: Schlafblock bringt Punkte (Standard 30, im Block-Editor einstellbar). Bildschirm an/aus in der Schlafzeit (Beginn bis Ende des Schlafblocks) wird nur als Zeitpunkte erfasst; bis 1 Min am Stück zählt nicht, sonst zieht jede angefangene Minute 1/60 ab, ab 60 Min 0. Gutschrift beim ersten „Aufstehen“ mit Zusammenfassung (im Wecker und im Quests-Tab „Heute Morgen“).
  - Aufstehen und Schlafen haben keinen „Erledigt“-Knopf auf Heute (zählt der Wecker). Gespeicherte Pläne bekommen einmalig Aufstehen 20 / Schlafen 30, falls dort 0 stand.
- Seit 1.11.0 To-do-Liste im Quests-Tab (über den Extra-Quests): täglich wiederkehrend, Standard Frühstück 05:45, Mittagessen 13:00, Abendessen 18:30 (je 5 P; seit 1.11.1 passend zum Plan, eine schon bearbeitete Liste bleibt). Antippen hakt ab, nochmal tippen nimmt zurück, am neuen Tag wieder offen. „Bearbeiten“: Name, Uhrzeit (optional), Punkte 0–10, löschen (Frühstück nicht löschbar, braucht der Wecker), Eintrag hinzufügen. Frühstück abhaken beendet die Wecker-Wiederholungen.
- Seit 1.10.0: Aktivitätsname auf Heute und Karte deutlich größer (68 sp, Umbruch an Wortgrenzen, bis zu 3 Zeilen, schrumpft statt abzuschneiden; oberer Teil von Heute rollt notfalls).
- Seit 1.10.0 Punkte für erledigte Blöcke: Jeder Block hat ein Punktefeld (Standard 0, beide „Lernen“ 20; alte gespeicherte Pläne bekommen Lernen = 20). Heute zeigt für jeden schon begonnenen Block mit Punkten eine Zeile „Lernen erledigt?“ (+20 P); Tippen gibt die Punkte, nochmal tippen nimmt zurück, einmal pro Block und Tag, am nächsten Tag wieder offen. Gleiche Punkte und Logik wie Extra-Quests (zählt im Quests-Tab nicht als Extra-Quest). Wird ein Block in Startzeit oder Name geändert, gilt er als neu. Punktzahl pro Block im Block-Editor der Optionen (0–999, 0 = kein Knopf), Palette „Lernen“ bringt 20 mit.
- Seit 1.10.0 Hintergrund auf Heute und Karte: stark gedimmt (Deckkraft max. ca. 25 %), in Block- bzw. Rahmenfarbe, Canvas, bewegt sich nur sichtbar und mit „Bewegung“, höchstens 30 Bilder/s, folgt der Flüssigkeit. In Optionen → Karte gestalten abschaltbar und wählbar.
- Navigation unten: Heute, Kalender, Quests, Shop, Optionen (Beschriftung 10 sp, enge Sperrung, einzeilig). Aktiver Tab mit Strich in der Farbe des laufenden Blocks.
- Heute: Sanduhr-Leiste über die ganze Höhe am linken Rand, Blockname groß, Hinweis, Restzeit in Mono und Blockfarbe, Danach mit Uhrzeit, Tagesband 00–24 mit Jetzt-Strich.
- Kalender: Datum, Zeitleiste aller Blöcke mit Uhrzeiten; Vergangenes gedimmt, aktueller Block hervorgehoben und anteilig gefüllt, scrollt zum aktuellen Block.
  - Baukasten (seit 1.8.0, „Bearbeiten“ oben rechts): Zeitleiste 00–24 maßstäblich, rechts Palette mit 14 Bausteinen (Schlafen, Aufstehen, Lernen, Uni, Mensa, Nap, Sport, Essen, Duschen, Lesen, Discord und frei, Handy weg, Licht dimmen, Eigener Block). Baustein lange drücken und in den Tag ziehen, Block lange drücken und verschieben, Griff links an jeder Grenze senkrecht ziehen ändert die Länge beider Nachbarn (min. 5 Min), Antippen öffnet den Block-Editor aus den Optionen, Ziehen auf „Löschen“ (erscheint unten rechts) entfernt. Alles rastet in 5 Minuten ein, Haptik bei jedem Einrasten, Kacheln gleiten weich an ihren neuen Platz, Auto-Scroll am Rand. Änderungen speichern sofort (Heute, Benachrichtigung, Karte); Optionen-Editor und „Standard wiederherstellen“ bleiben.
  - Regeln: Der Plan speichert nur Startzeiten, ist daher immer lückenlos und überlappungsfrei. Ablegen teilt den Block, in den man fällt (er läuft danach weiter); ist bis zum nächsten Block zu wenig Platz, endet der neue Block dort, nichts wird überschrieben. Verschieben innerhalb der Nachbarn schiebt beide Grenzen mit (Nachbarn werden länger/kürzer), weiter weg springt der Block (der vorige füllt die Lücke) und teilt das Ziel. Abgelehnt mit Meldung: Ablegen genau auf eine bestehende Startzeit, Löschen des letzten Blocks. Sehr kurze Blöcke (unter ca. 15 Min) lassen sich schwer greifen; dann über Griffe oder Optionen.
- Quests (früher „Shop“): Punktestand (Währung „P“), 6 Extra-Quests (Gym 30, Liegestütze 10, Spaziergang 10, Kapitel lesen 10, Aufräumen 15, Kalt duschen 5). Einmal pro Tag abhakbar, nochmal tippen nimmt zurück, am neuen Tag wieder offen.
- Shop: Punkte gegen Artikel tauschen, nach Kategorie gruppiert, Kauf mit zweitem Tipp bestätigt (zu wenig Punkte → Hinweis „Noch X P sammeln“). Erste Kategorie Kartenrahmen, 9 Stufen mit eigener Canvas-Form: Linie (gratis), Fase 40, Doppel 150 (Schein), Segment 250 (gestrichelte Kontur, pulsiert), Prisma 400 (doppelte Fase, Eckwinkel, umlaufender Glanz), Gegenlauf 600 (zwei Konturen, Glanz außen im und innen gegen den Uhrzeigersinn), Funken 800 (Lichtpunkte wandern in zwei Richtungen und funkeln, Eckakzente pulsieren), Spektrum 1100 (Glanz als Verlauf von der Nachbarfarbe zur Blockfarbe, Innenlinie in Nachbarfarbe), Hologramm 1500 (baut sich beim Erscheinen und Blockwechsel in 1,4 s auf, Scanband hellt nur den Rahmen auf, feine Skala rechts, leichtes Flimmern). Bewegung nur bei sichtbarer Karte, zeitbasiert (Lage aus der Systemzeit, Bildrate bestimmt nur, wie oft gezeichnet wird), Bildrate wählbar (Standard 30), in Optionen abschaltbar. Vorschauen in Listen statisch.
  - Lange drücken auf einen Rahmen (auch ungekauft, kostenlos): Vollbild-Vorschau über der App, nutzt dieselbe `LockCard` wie der Sperrbildschirm (Uhrzeit, Block, Restzeit, Sanduhr, Rahmen); Bewegung dort immer an (unabhängig von der Option), Hologramm baut sich auf. Unten „Vorschau · Name · Preis“. Tippen, Wischen oder Zurück schließt. Hinweis „Lange drücken: Vorschau auf der Karte.“ unter der Kategorie. „Winkel“ (80) wurde in 1.4.0 entfernt: Besitzer bekommen beim App-Start 80 P zurück, Auswahl fällt auf „Linie“ (`RetiredItems` in `data/Shop.kt`, `ShopState.withoutRetired`).
  - Dritte Kategorie Hintergründe (seit 1.10.0): Schlicht (ruhiger Verlauf, gratis, Standard), Regen 60 (feine Linien fallen), Partikel 100 (sinken und funkeln), Raster 150 (Punktraster, heller Streifen wandert), Aurora 250 (weiche Lichtbänder). Unbekannte oder ungekaufte IDs fallen auf Schlicht zurück. Lange drücken zeigt die Karte mit diesem Hintergrund (bewegt).
  - Zweite Kategorie Rahmenfarben (gelten für Rahmen und Sanduhr der Karte): einfarbig Cyan (Standard, gratis), Weiß, Violett, Orange, Grün, Rot je 30; Verläufe Lagune (Blau–Türkis–Grün) 120, Bonbon (Hellblau–Pink) 120, Sonnenuntergang (Rot–Orange–Gelb) 160, Nebel (Violett–Magenta) 160, Frühling (Grün–Gelb) 160, Chrom (Silber–Weiß) 200, Regenbogen 350. Verlauf läuft entlang der Kontur und dreht sich bei bewegten Rahmen mit dem Glanz (6 s). Shop-Zeilen zeigen bei Farben deinen Rahmen in dieser Farbe; lange drücken auf eine Farbe zeigt die Karte mit deinem Rahmen in dieser Farbe (auch ungekauft).
- Optionen:
  - Schalter für die Sperrbildschirm-Karte, Status der Erlaubnisse („Über anderen Apps anzeigen“, Benachrichtigungen) mit Sprung in die Systemeinstellungen, Xiaomi-Hinweis.
  - Tagesplan bearbeiten: Block antippen → Startzeit, Name, Hinweis, Farbe ändern, löschen; Block hinzufügen; „Standard wiederherstellen“ (zweimal tippen). Ungültiges wird abgewiesen (leerer Name, doppelte Startzeit, letzter Block).
  - Karte gestalten: große Live-Vorschau der aktuellen Kombination (bewegt sich, wenn Bewegung an), gekaufte Rahmen auswählen, gekaufte Rahmenfarben als Farbfelder auswählen, Schalter „Bewegung“, Auswahl „Flüssigkeit“: Sparsam 15, Flüssig 30 (Standard), Sehr flüssig 60 Bilder/s (gilt für Karte, Shop-Vorschau und Live-Vorschau; gespeichert als `fps`, ungültige Werte → 30).
  - Punktestand zurücksetzen (zweimal tippen; Käufe bleiben).
- Sperrbildschirm-Karte: Vollbild (auch hinter Status-/Navigationsleiste und Kamera-Aussparung), Uhrzeit groß oben links mit Datum, Jetzt (seit), Blockname groß, Restzeit, Danach mit Uhrzeit, Sanduhr-Leiste über die ganze Höhe am linken Rand, gewählter Kartenrahmen 3 dp innerhalb der sicheren Fläche (Sanduhr liegt innen). Seit 1.6.0 nutzt die Karte keine Blockfarben mehr, sondern die gewählte Rahmenfarbe (Standard Cyan, `DefaultCardAccent` in `ui/CardPaint.kt`) für Rahmen, Sanduhr (bei Verlauf senkrechter Verlauf), Restzeit und Marken; Hologramm baut sich bei Blockwechsel trotzdem neu auf (`rebuildKey`). Wischen: die ganze Fläche folgt dem Finger, schließt ab 20 % der Breite oder bei schnellem Wisch (≥ 400 dp/s), sonst federt sie zurück; schneller Wisch zurück zur Mitte bricht ab (Logik in `logic/SwipeDismiss.kt`, getestet). Mittleres 200-dp-Band ist von der Zurück-Geste ausgenommen. Entsperren schließt ebenfalls. Vordergrunddienst mit ruhiger Benachrichtigung (Block, Restzeit, Danach) öffnet die Karte, wenn der Bildschirm ausgeht (nicht während eines Anrufs), startet nach Neustart wieder, übernimmt Planänderungen sofort.
  - Braucht „Über anderen Apps anzeigen“ (sonst nur Benachrichtigung) und auf Android 13+ Benachrichtigungen. Xiaomi/HyperOS zusätzlich manuell: „Auf Sperrbildschirm anzeigen“, „Pop-up-Fenster im Hintergrund öffnen“, Autostart, Akku „Keine Einschränkungen“.
- Plan über Mitternacht, Unit-Tests für Plan-Logik, Speicherformat, Quests sowie Kauf und Rahmenwahl.
- Versionsnummer zentral in `version.properties`, in den Optionen ganz unten angezeigt („Kronos 1.11.1“).
- In-App-Update (seit 1.9.0, Optionen → Update): installierte Version, GitHub-Token (fine-grained, nur Repo Kronos, Contents: Read-only; Eingabe verdeckt, danach nur „Token gespeichert“ + Löschen mit zweitem Tipp), „Nach Update suchen“ nur auf Knopfdruck. Neuere Version (numerischer Vergleich, Build-Anhang derselben Version zählt nicht) → Tag und Release-Hinweise, „Herunterladen und installieren“ mit Fortschritt und Abbrechen, APK (kronos-<Version>.apk, sonst kronos-debug.apk) nach cache/updates, dann System-Installer über FileProvider (`${applicationId}.updates`). Ohne Erlaubnis „Aus dieser Quelle installieren“ führt ein Knopf in die Systemeinstellung. Klare Meldungen für kein Netz, kein Token, Token abgelehnt (401), kein Zugriff (403/404), fehlende APK, Abbruch. Alte APKs werden beim Öffnen, vor jedem Download und bei „Aktuell“ gelöscht. Berechtigungen dafür: INTERNET, REQUEST_INSTALL_PACKAGES. Funktioniert nur, weil alle APKs mit `app/debug.keystore` signiert sind (geprüft: lokales Build und Release-APK haben dasselbe Zertifikat). Ein Tab-Wechsel während des Downloads bricht ihn ab.
- APK-Build über GitHub Actions, pro Push auf `main` ein Release `v<Version>` mit `kronos-<Version>.apk` (plus `kronos-debug.apk` für den festen Link), feste Debug-Signatur.

**Geplante Ideen** (nur auf Wunsch bauen):
- Foto-Erkennung für To-dos: lokal auf dem Handy (z. B. ML Kit Image Labeling), Foto vom Essen hakt den Eintrag ab. Vorbereitet: `completeTodo(…, TodoProof.Photo)` hakt nur ab, nimmt nie zurück. Noch nicht gebaut (bräuchte eine Kamera-Berechtigung und eine ML-Kit-Bibliothek).
- Termin-Import (Termine sollen dann auch im Kalender erscheinen).
- Einkaufsliste.
- Hintergrundbilder zum Auswählen, mit Effekten.
- Kartenrahmen optional auch auf der Heute-Seite.

**Offene Punkte:**
- Wecker noch nicht auf dem Handy geprüft. Grenzen: HyperOS/Xiaomi kann Apps trotz Einstellungen beenden oder Vollbild blockieren (dann nur Benachrichtigung oder verspätet); ohne „Wecker und Erinnerungen“ klingelt er nur ungefähr; Wecker-Lautstärke 0 = nur Vibration. Zeitzonenwechsel setzt den Wecker erst beim nächsten App-Start neu. Ist nur der Wecker an, bleibt die Plan-Benachrichtigung des Dienstes trotzdem sichtbar.
- Ohne Wecker gibt es keine Punkte für Aufstehen und Schlafen.
- Kalender zeigt nur Blöcke, noch keine Termine (es gibt noch kein Termin-Modell).
- Extra-Quests sind fest im Code (`data/Quests.kt`).
- Punkte können negativ werden, wenn man nach einem Kauf eine Quest zurücknimmt (bewusst, sonst ließen sich Punkte doppelt ausgeben).
- Noch nicht auf einem echten Handy geprüft: Kartenrahmen (Abstand zur Sanduhr, Schein, Bewegung, Akku), 5 Tabs auf kleinen Bildschirmen, neues Design, Plan-Editor (Tastatur), Layout bei kleinen Bildschirmen, Sperrbildschirm-Karte (vor allem auf Xiaomi; neues Vollbild und Wischgefühl).
- Grenzen der Karte: Android erlaubt keine echte Sperrbildschirm-Erweiterung; die Karte ist eine eigene Activity über dem Sperrbildschirm. Bei sehr starkem Akku-Sparen kann der Hersteller den Dienst beenden.
- Wechsel auf den festen Schlüssel: die zuvor installierte Version (alter, zufälliger CI-Schlüssel) muss einmal deinstalliert werden; danach gehen Updates drüber.

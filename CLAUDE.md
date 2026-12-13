# Kronos – Grundregeln

- Android-Tagesplan-App für Oscar (Kotlin, Jetpack Compose, Material 3).
- Läuft komplett lokal auf dem Handy: keine KI, kein API-Schlüssel, keine Abos, kein Server, keine Kosten, keine INTERNET-Berechtigung.
- Neue Funktionen nur auf ausdrücklichen Wunsch.
- **App-Zusammenfassung unten immer sofort aktualisieren**, wenn neue Ideen oder Änderungen besprochen oder gebaut werden, damit jede neue Sitzung den Stand kennt.

## Bauen

- Kein Gradle-Wrapper im Repo. Lokal: Android SDK unter `%LOCALAPPDATA%\Android\Sdk` (ANDROID_HOME), Gradle unter `%LOCALAPPDATA%\gradle\gradle-8.14.3\bin\gradle.bat`. Bauen und testen: `gradle.bat assembleDebug testDebugUnitTest`.
- GitHub Actions (`.github/workflows/build.yml`, Gradle 8.14.3) baut bei jedem Push das Artifact `tagesplan-debug`, auf `main` zusätzlich das Release `latest`.

## Git

- Claude darf selbst `git add`, `commit` und `push` auf `main` ausführen, mit kurzer, klarer Commit-Nachricht.
- Erst committen, wenn der lokale Build (inkl. Tests) läuft.
- Nie Force-Push, nie History umschreiben (kein rebase, amend, reset auf gepushte Commits).
- Nach dem Push Oscar kurz sagen, was drin ist.

## App-Zusammenfassung

**Zweck:** Android-Tagesplaner, der zeigt, was gerade dran ist, wie lange noch, und was danach kommt. Komplett lokal, keine KI, kein Server, keine Kosten.

**Design:** Minimalistisch, sauber, anpassbar, aber mit echter Gestaltungsarbeit, kein Material-Standardlook. Immer dunkel. Fast schwarzer Grund (`Ink`), warme Neutraltöne, gedämpfte Blockfarben gleicher Helligkeit. Schriften: Instrument Serif (Blocknamen, Hinweise kursiv) und Space Grotesk (Zahlen mit festen Ziffernbreiten, Labels). Lizenzen (OFL) in `licenses/`.

**Aufbau** (`app/src/main/java/de/oscar/tagesplan/`):
- `MainActivity.kt`: Einstieg; Uhr läuft nur, solange die App sichtbar ist.
- `ui/KronosApp.kt`: Rahmen mit Navigation unten (Heute, Kalender, Shop), gemeinsamer Minutentakt, Quest-Zustand.
- `ui/StartScreen.kt`: Heute (Block, Hinweis, Leiste in Blockfarbe, Restzeit, Danach, Tagesband 00–24).
- `ui/CalendarScreen.kt`: Zeitleiste des Tages; Zeilenhöhe folgt der Dauer.
- `ui/ShopScreen.kt`: Punktestand und Extra-Quests zum Abhaken.
- `ui/theme/Theme.kt`: Farben (`Ink`), Schrifthierarchie (`Type`), `TagesplanTheme`.
- `data/PlanBlock.kt`, `data/DefaultPlan.kt`: Block-Modell, Standard-Tagesplan, Blockfarben.
- `data/Quests.kt`: Liste der Extra-Quests (ID nie ändern, sie wird gespeichert).
- `data/QuestStore.kt`: speichert Punkte und erledigte Quests (SharedPreferences, lokal).
- `logic/PlanStatus.kt`: aktueller/nächster Block, Restzeit, Fortschritt, Tagessegmente, Formatierung.
- `logic/QuestState.kt`: Punkte, Abhaken/Rücknahme, Tageswechsel.
- `lock/LockCardService.kt`: Vordergrunddienst (Benachrichtigung, öffnet Karte bei Bildschirm aus) und `BootReceiver`.
- `lock/LockCardActivity.kt`: Karte über dem Sperrbildschirm (wegwischbar).
- `lock/LockCardSetting.kt`: Schalter auf „Heute“ samt Erlaubnis-Abfrage.
- Tests: `app/src/test/.../logic/`. Schriften: `app/src/main/res/font/`.

**Standard-Tagesplan** (jeden Tag gleich):
05:00 Aufstehen und Licht an · 06:00 Daily Rewards (Petit Planet, max. 15 Min) · 06:15 Lernen · 09:00 Uni (bis 13:00) · 13:00 Mensa · 13:30 Nap (20 Min, Wecker) · 13:50 Lernen · 18:00 Discord und frei · 20:00 Licht dimmen · 21:30 Handy weg · 22:00 Schlafen (bis 05:00)

**Fertig:**
- Navigation unten: Heute, Kalender, Shop (Textlabels, feiner Strich für aktiv).
- Heute im eigenen Design: Blockname groß in Serif, Hinweis kursiv, Leiste in Blockfarbe, die von oben abläuft, Restzeit, nächster Block, Tagesband mit Jetzt-Strich.
- Kalender: heutiges Datum, Zeitleiste aller Blöcke mit Uhrzeiten; Vergangenes gedimmt, aktueller Block hervorgehoben und anteilig gefüllt, scrollt zum aktuellen Block.
- Shop: Punktestand (Währung „P“), 6 Extra-Quests (Gym 30, Liegestütze 10, Spaziergang 10, Kapitel lesen 10, Aufräumen 15, Kalt duschen 5). Einmal pro Tag abhakbar, nochmal tippen nimmt zurück, am neuen Tag wieder offen. Punkte bleiben gespeichert.
- Sperrbildschirm-Karte (Schalter unten auf „Heute“): Uhrzeit oben links, große Karte mit aktuellem Block (seit), Restzeit, Danach mit Uhrzeit; Sanduhr-Leiste in Blockfarbe; zur Seite wischen schließt, Entsperren schließt auch. Ein Vordergrunddienst zeigt dazu eine ruhige Benachrichtigung (Block, Restzeit, Danach) und öffnet die Karte, wenn der Bildschirm ausgeht (nicht während eines Anrufs). Startet nach Neustart wieder.
  - Braucht „Über anderen Apps anzeigen“ (sonst nur Benachrichtigung) und auf Android 13+ Benachrichtigungen. Xiaomi/HyperOS zusätzlich manuell: „Auf Sperrbildschirm anzeigen“, „Pop-up-Fenster im Hintergrund öffnen“, Autostart, Akku „Keine Einschränkungen“.
- Aktualisierung genau zum Minutenwechsel, nur bei sichtbarer App.
- Plan über Mitternacht, Prüfung auf doppelte Startzeiten, Unit-Tests.
- APK-Build und Release über GitHub Actions.

**Geplante Ideen** (nur auf Wunsch bauen):
- Termin-Import (Termine sollen dann auch im Kalender erscheinen).
- Einkaufsliste.
- Hintergrundbilder zum Auswählen, mit Effekten.
- Shop erweitern: Hintergründe oder Farben mit Punkten freischalten.

**Offene Punkte:**
- Kalender zeigt nur Blöcke, noch keine Termine (es gibt noch kein Termin-Modell).
- Plan und Quests sind fest im Code; Bearbeiten in der App gibt es noch nicht.
- Noch nicht auf einem echten Handy geprüft: Layout bei kleinen Bildschirmen und sehr langen Blocknamen, Sperrbildschirm-Karte (vor allem auf Xiaomi).
- Grenzen der Karte: Android erlaubt keine echte Sperrbildschirm-Erweiterung; die Karte ist eine eigene Activity über dem Sperrbildschirm. Bei sehr starkem Akku-Sparen kann der Hersteller den Dienst beenden.

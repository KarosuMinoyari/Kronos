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
- `MainActivity.kt`: Einstieg; Minutentakt läuft nur, solange die App sichtbar ist.
- `ui/StartScreen.kt`: Startbildschirm (Karte „Jetzt“, Restzeit, ablaufende Leiste, „Danach“).
- `ui/theme/Theme.kt`: Farben (`Ink`), Schrifthierarchie (`Type`), `TagesplanTheme`.
- `data/PlanBlock.kt`: Block = Titel, Startzeit, optionaler Hinweis, Farbe. Läuft bis zum nächsten Block.
- `data/DefaultPlan.kt`: Standard-Tagesplan und Blockfarben.
- `logic/PlanStatus.kt`: aktueller/nächster Block, Restzeit, Fortschritt, Tagessegmente, Formatierung.
- Tests: `app/src/test/.../logic/PlanStatusTest.kt`. Schriften: `app/src/main/res/font/`.

**Standard-Tagesplan** (jeden Tag gleich):
05:00 Aufstehen und Licht an · 06:00 Daily Rewards (Petit Planet, max. 15 Min) · 06:15 Lernen · 09:00 Uni (bis 13:00) · 13:00 Mensa · 13:30 Nap (20 Min, Wecker) · 13:50 Lernen · 18:00 Discord und frei · 20:00 Licht dimmen · 21:30 Handy weg · 22:00 Schlafen (bis 05:00)

**Fertig:**
- Aktueller Block, Restzeit (auf Minuten aufgerundet), senkrechte Leiste, die von oben nach unten abläuft, nächster Block mit Startzeit.
- Aktualisierung genau zum Minutenwechsel, nur bei sichtbarer App.
- Plan über Mitternacht, Prüfung auf doppelte Startzeiten, Unit-Tests.
- APK-Build und Release über GitHub Actions.

**Geplante Ideen** (nur auf Wunsch bauen):
- Sperrbildschirm-Karte mit Sanduhr-Leiste.
- Termin-Import.
- Einkaufsliste.
- Hintergrundbilder zum Auswählen, mit Effekten.

**Offene Punkte:**
- Neues Design ist vorbereitet, aber noch nicht im Startbildschirm: `StartScreen` nutzt noch Standard-Material-Stile statt `Type`/`Ink`, und Blockfarben, Hinweise (`hint`) und `daySegments` werden noch nicht angezeigt.
- Plan ist fest im Code; Bearbeiten in der App gibt es noch nicht.

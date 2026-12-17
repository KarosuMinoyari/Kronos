# Kronos

Minimalistische Android-App (Kotlin, Jetpack Compose) für den Tagesplan: zeigt, was gerade dran ist, wie lange noch und was danach kommt. Läuft lokal auf dem Handy – keine KI, keine Konten, keine Kosten. Internet nur für die Update-Suche: auf Knopfdruck oder, wenn in den Optionen eingeschaltet, einmal beim Öffnen der App.

## APK

- Neueste APK: <https://github.com/KarosuMinoyari/Kronos/releases/latest/download/kronos-debug.apk> (privates Repo: nur mit Zugang).
- Jeder Push auf `main` erzeugt ein Release `v<Version>` mit `kronos-<Version>.apk` (Workflow **Kronos Build**, `.github/workflows/build.yml`). Jeder Push auf einen anderen Branch liefert unter **Actions → Artifacts** die Datei **kronos-debug** (ZIP mit der APK).
- In der App: Optionen → App → Update sucht nach neuen Versionen und installiert sie über den Android-Installer (braucht einen nur lesenden GitHub-Token). Optional „Automatisch nach Updates suchen“ (Standard aus): dann einmal pro App-Start, eine neue Version wird nur angezeigt.

Die Version steht in `version.properties`. Im Repository liegt kein Gradle-Wrapper; der Workflow nutzt eine feste Gradle-Version. Lokal bauen: `gradle assembleDebug testDebugUnitTest`.

## Package-Struktur

Unter `app/src/main/java/de/oscar/tagesplan/`. Jedes Package ist nach Schichten geteilt: `daten` (Speichern, Netz), `logik` (reine Regeln, meist als `object`, mit Unit-Tests), `ui` (Compose).

| Package | Inhalt |
| --- | --- |
| `tagesplan` | Tabs Heute und Kalender (Tag, 3 Tage, Woche), Baukasten, Plan-Editor, Wochenplan-Import |
| `kueche` | Küche: Vorrat, Rezepte, Mahlzeiten, Nährwerte, Kassenbon |
| `quests` | Quests: Saison, Tagesquests, eigene Aufgaben, Tagesbewertung, Streak |
| `shop` | Shop |
| `nachtmodus` | Nachtuhr und App-Sperre |
| `einstellungen` | Optionen und In-App-Update |
| `global` | Alles, was mehrere Tabs brauchen: Tagesplan-Modell und -Regeln, XP und Punkte, Aufgaben, Funktions-Schalter, Theme, Bausteine, Effekte |
| `app` | App-Rahmen, der die Tabs zusammensetzt |
| `alarm`, `lock`, `night` | Android-Komponenten (Wecker, Benachrichtigungen, Sperrbildschirm-Karte, Bedienungshilfe) |

### Regeln

- Tab-Packages (`tagesplan`, `kueche`, `quests`, `shop`, `nachtmodus`) importieren nicht voneinander. Was zwei brauchen, gehört nach `global`.
- `einstellungen` und `app` setzen die Tabs zusammen und dürfen sie benutzen.
- `alarm`, `lock` und `night` behalten ihre Namen: Android kennt Wecker, Dienste und die erteilte Bedienungshilfe über den Klassennamen. `MainActivity` und `KronosApplication` bleiben aus demselben Grund oben.
- Die Application-ID `de.oscar.tagesplan`, Preferences-Schlüssel und Speicherformate nie ändern.

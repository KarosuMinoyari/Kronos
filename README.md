# Kronos

Minimalistische Android-App (Kotlin, Jetpack Compose) für den Tagesplan: zeigt, was gerade dran ist, wie lange noch und was danach kommt. Läuft lokal auf dem Handy – keine KI, keine Konten, keine Kosten. Internet nur für die Update-Suche: auf Knopfdruck oder, wenn in den Optionen eingeschaltet, einmal beim Öffnen der App.

## APK

- Neueste APK: <https://github.com/KarosuMinoyari/Kronos/releases/latest/download/kronos-debug.apk> (privates Repo: nur mit Zugang).
- Jeder Push auf `main` erzeugt ein Release `v<Version>` mit `kronos-<Version>.apk` (Workflow **Kronos Build**, `.github/workflows/build.yml`). Jeder Push auf einen anderen Branch liefert unter **Actions → Artifacts** die Datei **kronos-debug** (ZIP mit der APK).
- In der App: Optionen → App → Update sucht nach neuen Versionen und installiert sie über den Android-Installer (braucht einen nur lesenden GitHub-Token). Optional „Automatisch nach Updates suchen“ (Standard aus): dann einmal pro App-Start, eine neue Version wird nur angezeigt.

Die Version steht in `version.properties`. Im Repository liegt kein Gradle-Wrapper; der Workflow nutzt eine feste Gradle-Version. Lokal bauen: `gradle assembleDebug testDebugUnitTest`.

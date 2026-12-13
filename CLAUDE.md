# Kronos – Grundregeln

- Android-Tagesplan-App für Oscar (Kotlin, Jetpack Compose, Material 3).
- Läuft komplett lokal auf dem Handy: keine KI, kein API-Schlüssel, keine Abos, kein Server, keine Kosten, keine INTERNET-Berechtigung.
- Design: sehr minimalistisch, sauber, anpassbar.
- Claude führt kein git aus (kein commit, push, pull). Oscar pusht selbst am Laptop.
- Die APK baut GitHub Actions (`.github/workflows/build.yml`) bei jedem Push als Artifact `tagesplan-debug`. Auf `main` zusätzlich als Release `latest`.
- Kein Gradle-Wrapper im Repo; der Workflow nutzt eine feste Gradle-Version (8.14.3). Lokal: Android SDK unter `%LOCALAPPDATA%\Android\Sdk` (ANDROID_HOME), Gradle unter `%LOCALAPPDATA%\gradle\gradle-8.14.3\bin\gradle.bat`. Bauen und testen mit `gradle.bat assembleDebug testDebugUnitTest`.
- Neue Funktionen nur auf ausdrücklichen Wunsch.

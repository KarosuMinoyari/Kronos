# Tagesplan

Minimalistische Android-App (Kotlin, Jetpack Compose, Material 3), die zeigt, was gerade dran ist und was danach kommt. Läuft komplett lokal – keine Internet-Berechtigung, keine Konten, keine Kosten.

## APK über GitHub bauen

Bei jedem Push (jeder Branch) baut GitHub Actions (`.github/workflows/build.yml`) die Debug-APK; auf `main` zusätzlich als Release „latest“:

1. Änderungen pushen.
2. Im Repository auf **Actions** → Lauf **Build Debug-APK** öffnen.
3. Unten unter **Artifacts** die Datei **tagesplan-debug** herunterladen (ZIP mit der APK).
4. APK aufs Handy kopieren und installieren („Unbekannte Apps installieren“ für den Dateimanager erlauben).

Im Repository liegt kein Gradle-Wrapper; der Workflow nutzt eine fest eingestellte Gradle-Version über `gradle/actions/setup-gradle`. Lokal kann man in Android Studio bauen oder den Wrapper einmal mit `gradle wrapper` erzeugen.

# Updates und Netz (Kronos)

Kronos läuft lokal. **Netz nur auf Knopfdruck oder wenn der Nutzer den Auto-Update-Schalter aktiviert hat.** Genutzt wird es ausschließlich für die Update-Suche bei der GitHub API, mit dem eigenen, verschlüsselt auf dem Handy gespeicherten Token.

## Manuell

Optionen → App → Update → „Nach Update suchen“. Ist eine neuere Version da, erscheinen die Release-Hinweise und „Herunterladen und installieren“.

## Automatisch (optional, Standard aus)

Schalter „Automatisch nach Updates suchen“ unter Optionen → App → Update.

- Ist er an, fragt die App beim Öffnen **einmal pro App-Start** das neueste Release ab, auf demselben Weg wie die manuelle Suche.
- Bei einer neueren Version erscheint unter der Kopfzeile „Update vX verfügbar“. Antippen öffnet die Update-Seite mit den Release-Hinweisen und „Herunterladen und installieren“.
- Es wird **nie still installiert**: Der Download startet erst nach dem Tippen, und der Installer von Android bleibt der letzte Schritt.
- Fehler wie kein Netz, kein Token oder ein abgelehnter Token stören nicht. Sie erscheinen nur als kleiner Hinweis unter dem Schalter.
- Ist der Schalter aus, gibt es keinen Netzzugriff ohne Knopfdruck.

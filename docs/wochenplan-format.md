# Wochenplan-Format (Kronos)

Kronos kann einen Wochenplan als JSON-Datei laden, auf zwei Wegen:
- **Optionen → Tagesplan → Wochenplan → Wochenplan laden**.
- **Teilen**: Datei oder Text (z. B. die Antwort aus einem KI-Chat) über das Android-Teilen-Menü an Kronos schicken, oder im Dateimanager „Öffnen mit Kronos“. Kronos erkennt den Wochenplan am Feld `wochenplan`, `daten` oder `aufgaben` (Version 1 bis 3), übernimmt ihn sofort und zeigt oben „Wochenplan übernommen: n Tage“ (beim Ersetzen mit dem Zusatz „bisherige Wochentage ersetzt“) bzw. „n Daten übernommen“. Ungültige oder fremde Inhalte ändern nichts und zeigen eine Fehlermeldung. Dateien über 1 MB werden abgelehnt. Gelesen werden nur lokale Inhalte, kein Netz; die Datei selbst wird nicht gespeichert (nur der geprüfte Wochenplan, wie beim Laden in den Optionen).

Jeder Wochentag kann zwei Dinge haben:
- **Termine** (Uni, Pause, Mensa, Nachhilfe) mit Beginn und Ende.
- Optional eine **Vorlage**: einen kompletten Tagesplan für genau diesen Wochentag.

Die App nimmt automatisch den heutigen Wochentag und baut den Tag so auf:

| Tag hat … | Ergebnis |
|-----------|----------|
| Vorlage und Termine | Die Vorlage ersetzt den normalen Tagesplan komplett, die Termine werden in die Vorlage eingefügt. |
| nur Termine | Die Termine werden in den normalen Tagesplan eingefügt (wie bisher). |
| nur Vorlage | Die Vorlage ersetzt den normalen Tagesplan. |
| nichts | Es gilt der normale Tagesplan. |

„Eingefügt“ heißt: Während eines Termins wird der Termin angezeigt. An seinem Ende geht der Block weiter, der dort ohnehin laufen würde.

Seit Version 3 gibt es außerdem **einzelne Daten und Zeiträume** (`daten`, z. B. Prüfung, Feiertag, Ferien), die dem Wochentag vorgehen, und einen **Gültigkeitszeitraum** der Wochentage (`zeitraum`, z. B. das Semester). Siehe [Daten](#daten-seit-version-3).

Seit Kronos 1.51.0 kann dieselbe Datei auch **eigene Aufgaben** mitbringen (`aufgaben`, erscheinen im Quests-Tab). Siehe [Aufgaben](#aufgaben-seit-kronos-1510).

## Aufbau (Version 3)

Diese Datei gibt es auch in der App: Optionen → Tagesplan → Wochenplan → „Vorlage als Datei“ (speichern) oder „Vorlage kopieren“ (Zwischenablage).

```json
{
  "version": 3,
  "wochenplan": {
    "mo": {
      "vorlage": [
        { "start": "06:30", "titel": "Aufstehen und Frühstück", "farbe": "coral" },
        { "start": "07:15", "titel": "Weg zur Uni", "farbe": "teal" },
        { "start": "13:30", "titel": "Nap", "farbe": "violet", "wecker": true },
        { "start": "14:00", "titel": "Lernen", "hinweis": "Stoff vom Tag wiederholen", "farbe": "blue", "punkte": 20 },
        { "start": "18:00", "titel": "Kochen und Abendessen", "farbe": "orange" },
        { "start": "19:00", "titel": "Freizeit", "farbe": "green" },
        { "start": "22:30", "titel": "Schlafen", "farbe": "indigo" }
      ],
      "termine": [
        { "von": "08:00", "bis": "09:30", "titel": "Vorlesung A", "ort": "Hörsaal 1", "typ": "uni" },
        { "von": "09:30", "bis": "09:45", "typ": "pause" },
        { "von": "09:45", "bis": "11:15", "titel": "Übung B", "ort": "Raum 2", "typ": "uni" },
        { "von": "11:15", "bis": "12:00", "typ": "mensa" }
      ]
    },
    "di": [
      { "von": "10:00", "bis": "11:30", "titel": "Vorlesung C", "ort": "Hörsaal 2", "typ": "uni" },
      { "von": "16:00", "bis": "17:00", "titel": "Nachhilfe", "typ": "nachhilfe" }
    ],
    "mi": [],
    "do": [],
    "fr": [],
    "sa": [],
    "so": []
  },
  "daten": {
    "2027-01-01": { "modus": "ersetzen", "notiz": "Neujahr" },
    "2027-02-15": {
      "notiz": "Prüfung",
      "termine": [
        { "von": "09:00", "bis": "11:00", "titel": "Prüfung A", "ort": "Halle 1", "typ": "uni" }
      ]
    }
  }
}
```

Ein Tag ist **entweder** eine Liste von Terminen (`"di": [ … ]`) **oder** ein Objekt mit `termine`, `vorlage` und/oder `abend` (`"mo": { … }`). Ein fehlender Tag zählt als leer.

### Termine

| Feld | Pflicht | Bedeutung |
|------|---------|-----------|
| `von` | ja | Beginn, `"HH:MM"` im 24-Stunden-Format, z. B. `"08:00"` |
| `bis` | ja | Ende, `"HH:MM"`, muss nach `von` liegen. `"24:00"` (oder `"00:00"`) heißt Mitternacht. |
| `typ` | ja | genau einer von `uni`, `pause`, `mensa`, `nachhilfe` |
| `titel` | bei `uni` und `nachhilfe` sinnvoll | Name. Fehlt er, heißt der Termin wie sein Typ („Pause“, „Mensa“ …). |
| `ort` | nein | Ort oder Raum |

Jeder Typ sieht in der App anders aus: **Uni** blau, **Pause** grau, **Mensa** orange, **Nachhilfe** violett. Der Typ steht als Hinweis unter dem Namen (mit Ort, z. B. „Hörsaal 1 · Uni“).

### Vorlage

Die Vorlage hat dieselbe Struktur wie der Tagesplan in der App: Blöcke mit **Startzeit**. Jeder Block läuft bis zum Start des nächsten, der letzte über Mitternacht bis zum ersten. Ein Ende gibt es deshalb nicht.

| Feld | Pflicht | Bedeutung |
|------|---------|-----------|
| `start` | ja | Beginn, `"HH:MM"`. Keine zwei Blöcke mit derselben Startzeit. |
| `titel` | ja | Name des Blocks. Wie im Tagesplan erkennt die App „Aufstehen …“, „Schlafen …“ und „Kochen …“ am Namensanfang. |
| `hinweis` | nein | kurzer Text unter dem Namen |
| `farbe` | nein | eine der 15 Blockfarben: `coral`, `orange`, `yellow`, `lime`, `spring`, `green`, `teal`, `cyan`, `blue`, `indigo`, `violet`, `purple`, `magenta`, `rose`, `red`. Ohne Angabe: der Reihe nach. |
| `punkte` | nein | Punkte für „Erledigt“, 0–999. Ohne Angabe wie im Tagesplan: Lernen 20, Aufstehen 20, Schlafen 30, sonst 0. |
| `wecker` | nein | `true` oder `false` (ohne Anführungszeichen), Standard `false`. Bei `true` klingelt der Wecker am Ende des Blocks, also zum Start des nächsten Blocks, nur an diesem Wochentag (z. B. nach einem Nap). Gleicher Ton und gleiche Lautstärke wie der Wecker, ohne Punkte und ohne Wiederholung. Abschaltbar in Optionen → Wecker → „Nap-Wecker“. |

### Abend-Wahl

Optional kann ein Tag (in der Objekt-Form) eine Abend-Wahl haben. Ab einer Uhrzeit gilt dann eine von mehreren benannten Varianten, zum Beispiel „zuhause“ oder „mensa“. Namen und Blöcke kommen komplett aus der Datei.

```json
"mi": {
  "vorlage": [
    { "start": "06:30", "titel": "Aufstehen und Frühstück" },
    { "start": "14:00", "titel": "Lernen", "punkte": 20 }
  ],
  "abend": {
    "ab": "19:00",
    "standard": "zuhause",
    "varianten": {
      "zuhause": [
        { "start": "19:00", "titel": "Kochen und Abendessen", "farbe": "orange" },
        { "start": "20:00", "titel": "Freizeit", "farbe": "green" },
        { "start": "22:30", "titel": "Schlafen", "farbe": "indigo" }
      ],
      "mensa": [
        { "start": "19:00", "titel": "Weg zur Mensa", "farbe": "teal" },
        { "start": "19:20", "titel": "Mensa", "farbe": "orange" },
        { "start": "20:30", "titel": "Freizeit", "farbe": "green" },
        { "start": "22:30", "titel": "Schlafen", "farbe": "indigo" }
      ]
    }
  }
}
```

| Feld | Pflicht | Bedeutung |
|------|---------|-----------|
| `ab` | ja | Uhrzeit `"HH:MM"`, ab der die Variante gilt. |
| `standard` | ja | Name der Variante, die gilt, wenn nichts gewählt wurde. Muss in `varianten` vorkommen. |
| `varianten` | ja | Objekt mit mindestens einer benannten Variante. Jede ist eine Liste von Blöcken im Format der Vorlage (`start`, `titel`, `hinweis`, `farbe`, `punkte`, `wecker`). Kein Block darf vor `ab` beginnen. |

- Die Blöcke der gewählten Variante ersetzen alle Vorlage-Blöcke ab `ab`. Davor gilt die Vorlage des Tages, ohne Vorlage der normale Tagesplan. Beginnt die Variante nach `ab`, läuft bis dahin der vorige Block weiter. Termine liegen wie gewohnt darüber.
- Vor `ab` zeigen Heute und die Sperrbildschirm-Karte die Varianten als Auswahl (Anzeigename = Name mit großem Anfangsbuchstaben). Ein Tipp wählt für diesen Tag, der Plan passt sich sofort an. Ab `ab` ist die Wahl fest. Am nächsten Tag gilt wieder `standard`.
- Optional (Optionen → Tagesplan → Wochenplan → „Frage zur Abend-Wahl“, Standard an): 30 Minuten vor `ab` die Benachrichtigung „Wo isst du heute?“ mit einem Knopf je Variante (Android zeigt höchstens drei).
- Block-Wecker (`wecker`) und das Tages-Rating richten sich nach der gewählten Variante.

## Daten (seit Version 3)

Neben `wochenplan` darf die Datei zwei weitere Felder haben (beide optional, aber mindestens `wochenplan` oder `daten` muss da sein):

```json
{
  "version": 3,
  "zeitraum": { "von": "2026-09-14", "bis": "2026-12-23" },
  "wochenplan": { … },
  "daten": {
    "2026-12-17": [ { "von": "09:00", "bis": "11:00", "titel": "Prüfung", "typ": "uni" } ],
    "2026-12-08": { "wie": "so", "notiz": "Feiertag" },
    "2026-12-24 bis 2027-01-06": { "modus": "ersetzen", "notiz": "Ferien" },
    "2027-01-07": { "notiz": "Nachprüfung", "termine": [ … ], "vorlage": [ … ] }
  }
}
```

### zeitraum

`von` und/oder `bis` als Datum. Die Wochentage aus `wochenplan` gelten nur in diesem Zeitraum (beide Tage eingeschlossen); davor und danach gilt der normale Tagesplan. Einträge unter `daten` gelten immer.

### daten

Schlüssel ist ein Datum (`"2026-12-17"` oder `"17.12.2026"`) oder ein Zeitraum (`"2026-12-24 bis 2027-01-06"`, auch `"…/…"`, höchstens 366 Tage). Wert ist entweder eine Liste von Terminen (Kurzform) oder ein Objekt:

| Feld | Pflicht | Bedeutung |
|------|---------|-----------|
| `termine` | nein | Termine wie bei einem Wochentag. |
| `vorlage` | nein | Eigene Tagesvorlage für dieses Datum (wie bei einem Wochentag, auch mit `wecker`). |
| `abend` | nein | Eigene Abend-Wahl für dieses Datum. |
| `modus` | nein | `"ergaenzen"` (Standard) oder `"ersetzen"`, siehe unten. |
| `wie` | nein | Wochentag (`mo` … `so`), der an diesem Datum statt des eigenen gilt, z. B. ein Feiertag `"wie": "so"`. Nur mit `ergaenzen`. Gilt auch außerhalb von `zeitraum`. |
| `notiz` | nein | Kurzer Text, z. B. „Prüfung“. Steht im Kalender unter dem Datum und in den Optionen. |

So wird ein Tag mit Eintrag aufgebaut:

| `modus` | Ergebnis |
|---------|----------|
| `ergaenzen` | Grundlage ist der Wochentag (bzw. `wie`). Die Termine des Datums kommen dazu; Termine des Wochentags, die sich mit ihnen überschneiden, fallen an diesem Tag weg. `vorlage` und `abend` des Datums ersetzen die des Wochentags, sonst gelten dessen. |
| `ersetzen` | Der Wochentag gilt an diesem Datum nicht. Es zählt nur, was der Eintrag selbst hat; ein leerer Eintrag (`{"modus":"ersetzen"}`) heißt: normaler Tagesplan, z. B. in den Ferien. |

- Zwei Einträge dürfen sich nur überschneiden, wenn einer ganz im anderen liegt und kürzer ist; dann gilt der kürzere (z. B. eine Prüfung mitten in den Ferien). Sonst wird die Datei abgelehnt.
- Fehlermeldungen nennen das Datum, z. B. „Do 17.12.2026, Termin 1: …“.

### Laden und Zusammenführen

- Eine Datei **mit** `wochenplan` ersetzt die Wochentage und den `zeitraum` (fehlt er, gilt keiner mehr).
- Eine Datei **ohne** `wochenplan` lässt Wochentage und Zeitraum stehen (ein `zeitraum` darin ersetzt nur den Zeitraum). So lässt sich z. B. eine einzelne Prüfung nachschieben.
- Einträge unter `daten` kommen immer zu den bisherigen dazu. Ein bisheriger Eintrag fällt weg, wenn ein neuer denselben Zeitraum hat oder sich mit ihm unerlaubt überschneidet. Liegt er ganz in einem neuen (oder umgekehrt), bleiben beide.
- Einträge, die vor mehr als 40 Tagen endeten, fallen beim nächsten Laden weg (bis dahin braucht sie das Tages-Rating).
- In den Optionen stehen die kommenden Daten; zweimal Tippen entfernt einen Eintrag, „Alle Daten entfernen“ alle (Wochentage bleiben).

## Aufgaben (seit Kronos 1.51.0)

Optionales Feld `aufgaben` (nur `"version": 3`): eine Liste eigener Aufgaben, dieselben wie im Quests-Tab unter „Bearbeiten“. Eine Datei darf nur `aufgaben` enthalten (dann bleibt der Wochenplan unverändert) oder sie zusammen mit `wochenplan`/`daten` bringen.

```json
{
  "version": 3,
  "aufgaben": [
    { "titel": "Koffer packen", "wann": "einmal", "datum": "2026-12-20", "stufe": "mittel" },
    { "titel": "2 h Lernen", "stufe": "schwer", "von": "2026-12-19", "bis": "2027-02-12", "ausser": ["2027-01-01"] },
    { "titel": "2 h Lernen (Wochenende)", "wann": "wochentage", "tage": ["sa", "so"], "von": "2027-01-16", "bis": "2027-02-07" },
    { "titel": "Miete überweisen", "wann": "laenger", "von": "2026-12-22", "dauer": 10 },
    { "titel": "Gym", "wann": "laenger", "von": "2026-12-21", "woche": true, "anzahl": 3, "wiederholen": true }
  ]
}
```

| Feld | Pflicht | Bedeutung |
|------|---------|-----------|
| `titel` | ja | Name der Aufgabe. |
| `stufe` | nein | `leicht` (10 XP, Standard), `mittel` (15), `schwer` (20); längere Aufgaben ×3. |
| `uhrzeit` | nein | `"HH:MM"`, nur Anzeige und Sortierung. |
| `wann` | nein | `taeglich` (Standard), `wochentage`, `einmal`, `laenger` (auch mit Umlauten geschrieben). |
| `datum` | bei `einmal` | Der Tag der Aufgabe. |
| `tage` | bei `wochentage` | Liste aus `mo`, `di`, `mi`, `do`, `fr`, `sa`, `so`. |
| `von`, `bis` | nein | Bei `taeglich`/`wochentage`: gilt nur von … bis (beide eingeschlossen, je optional). Bei `laenger`: `von` ist der Beginn (Pflicht), `bis` gibt es dort nicht. |
| `ausser` | nein | Bei `taeglich`/`wochentage`: Liste von Daten, an denen die Aufgabe nicht dran ist. |
| `dauer` | nein | Bei `laenger`: 1–28 Tage (Standard 7). |
| `woche` | nein | Bei `laenger`: `true` = Kalenderwoche Mo–So statt `dauer`. |
| `anzahl` | nein | Bei `laenger`: wie oft bis fertig, 1–20 (Standard 1). |
| `wiederholen` | nein | Bei `laenger`: `true` = danach beginnt gleich der nächste Zeitraum. |
| `id` | nein | Eigene Kennung (a–z, 0–9, `-`, `_`). Ohne: aus Titel und Beginn gebildet. |

- Daten wie überall als `"2026-12-17"` oder `"17.12.2026"`. Felder, die zur gewählten Art nicht passen, und unbekannte Felder werden mit Fehlermeldung abgelehnt („Aufgabe 3 („Koffer packen“): …“).
- **Nochmal laden** ersetzt Aufgaben mit derselben Kennung an ihrem Platz (Haken und Fortschritt bleiben), neue kommen ans Ende. Selbst angelegte Aufgaben bleiben unberührt. Aufgaben, die in einer neuen Datei fehlen, werden nicht gelöscht (von Hand unter „Bearbeiten“). Zwei Aufgaben mit gleichem Titel und Beginn brauchen deshalb ein eigenes `id`.
- Zeitraum und Ausnahmen kommen nur aus der Datei; der Editor zeigt sie („Aus der Datei: …“) und behält sie beim Speichern. Nach `bis` gilt die Aufgabe als „vorbei“.
- Erst werden die Aufgaben geprüft, dann der Wochenplan-Teil geladen, zuletzt die Aufgaben gespeichert: ein Fehler irgendwo ändert nichts. Meldung z. B. „67 Daten übernommen. Wochentage unverändert. 14 Aufgaben übernommen.“

## Regeln

- Termine eines Tages dürfen sich nicht überschneiden. Direkt aneinander (`bis` = nächstes `von`) ist erlaubt.
- Termine über Mitternacht hinaus gehen nicht; dafür am Folgetag ab `"00:00"` fortsetzen.
- Die Reihenfolge in den Listen ist egal, die App sortiert nach Uhrzeit.
- Ungültige Dateien werden abgelehnt, mit einer Meldung, was wo falsch ist (z. B. „Montag, Termin 2: …“ oder „Montag, Vorlage-Block 1: …“). Der bisherige Wochenplan bleibt dann unverändert.
- Eine neue Datei mit `wochenplan` ersetzt die bisherigen Wochentage; Daten werden zusammengeführt (siehe oben). „Wochenplan entfernen“ löscht Wochentage und Daten.
- Der eigene Tagesplan (Kalender → Bearbeiten) wird durch den Import nicht verändert.
- Wecker und Schlaf-Wertung richten sich weiter nach dem normalen Tagesplan, nicht nach einer Vorlage. Ausnahme: Block-Wecker über `wecker` in der Vorlage. Ein neuer Wochenplan ersetzt die alten Block-Wecker.
- Dateien im alten Format (`"version": 1`: `typ` frei, Tage nur als Listen; `"version": 2`: ohne `zeitraum` und `daten`) werden weiter gelesen.

Ein Prompt, mit dem ein KI-Chat aus einem Stundenplan-Foto eine passende Datei erstellt: [wochenplan-prompt.md](wochenplan-prompt.md).

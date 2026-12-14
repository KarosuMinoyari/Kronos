# Wochenplan-Format (Kronos)

Kronos kann einen Wochenplan als JSON-Datei laden: **Optionen → Tagesplan → Wochenplan → Wochenplan laden**.
Jeder Wochentag hat eigene Termine. Die App nimmt automatisch die Termine des heutigen Wochentags und legt sie über den normalen Tagesplan: Während eines Termins wird der Termin angezeigt, danach geht der Tagesplan weiter. An einem Tag ohne Termine gilt der normale Tagesplan.

## Aufbau

```json
{
  "version": 1,
  "wochenplan": {
    "mo": [
      { "von": "08:00", "bis": "09:30", "titel": "Beispiel", "ort": "Raum 1", "typ": "termin" }
    ],
    "di": [],
    "mi": [],
    "do": [],
    "fr": [],
    "sa": [],
    "so": []
  }
}
```

| Feld | Pflicht | Bedeutung |
|------|---------|-----------|
| `version` | ja | immer `1` |
| `wochenplan` | ja | Objekt mit den Tagen `mo`, `di`, `mi`, `do`, `fr`, `sa`, `so`. Ein fehlender Tag zählt als leer. |
| `von` | ja | Beginn, `"HH:MM"` im 24-Stunden-Format, z. B. `"08:00"` |
| `bis` | ja | Ende, `"HH:MM"`, muss nach `von` liegen. `"24:00"` (oder `"00:00"`) heißt Mitternacht. |
| `titel` | ja | Name des Termins, nicht leer |
| `ort` | nein | Ort oder Raum, darf leer sein |
| `typ` | nein | frei wählbarer Text, z. B. `"vorlesung"`, `"arbeit"`, `"termin"`. Gleicher Typ = gleiche Farbe. |

## Regeln

- Termine eines Tages dürfen sich nicht überschneiden. Direkt aneinander (`bis` = nächstes `von`) ist erlaubt.
- Termine über Mitternacht hinaus gehen nicht; dafür den Termin am Folgetag ab `"00:00"` fortsetzen.
- Die Reihenfolge der Termine in der Liste ist egal, die App sortiert nach Beginn.
- Ungültige Dateien werden abgelehnt, mit einer Meldung, was wo falsch ist. Der bisherige Wochenplan bleibt dann unverändert.
- Eine neue Datei ersetzt den ganzen bisherigen Wochenplan. „Wochenplan entfernen“ löscht ihn wieder.
- Der eigene Tagesplan (Kalender → Bearbeiten) wird durch den Import nicht verändert.

Ein Prompt, mit dem ein KI-Chat aus einem Stundenplan-Foto eine passende Datei erstellt: [wochenplan-prompt.md](wochenplan-prompt.md).

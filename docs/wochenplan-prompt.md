# Prompt: Stundenplan-Foto → Kronos-Wochenplan

Diesen Text zusammen mit einem Foto oder Screenshot des Stundenplans in einen KI-Chat geben. Unten bei „Zusatztermine“ die eigenen weiteren Termine eintragen (oder die Zeile „keine“ stehen lassen). Die Antwort als Datei mit der Endung `.json` speichern und in Kronos unter Optionen → Tagesplan → Wochenplan laden.

---

```text
Erstelle aus dem beigefügten Stundenplan-Bild eine JSON-Datei für die App „Kronos“.

Format (genau so, keine weiteren Felder):
{"version":1,"wochenplan":{"mo":[],"di":[],"mi":[],"do":[],"fr":[],"sa":[],"so":[]}}

Jeder Tag ist eine Liste von Terminen in dieser Form:
{"von":"HH:MM","bis":"HH:MM","titel":"...","ort":"...","typ":"..."}

Regeln:
- "von" und "bis" im 24-Stunden-Format mit zwei Stellen, z. B. "08:00". "bis" liegt nach "von".
- "titel": Name der Veranstaltung, so wie er im Plan steht (gern sinnvoll abgekürzt).
- "ort": Raum oder Ort, falls im Plan angegeben, sonst "".
- "typ": kurzer, frei gewählter Begriff für die Art des Termins, z. B. "vorlesung", "übung", "seminar", "arbeit", "termin". Gleiche Art = gleicher Begriff.
- Termine eines Tages dürfen sich nicht überschneiden. Überschneiden sich zwei, nimm den, der im Plan wichtiger aussieht, und nenne den anderen unter dem JSON.
- Tage ohne Termine bleiben leere Listen [].
- Nur Termine übernehmen, die jede Woche gleich stattfinden. Pausen nicht als Termine eintragen.
- Wenn etwas im Bild nicht lesbar ist, rate nicht: lass den Termin weg und nenne ihn unter dem JSON.

Zusatztermine (nicht auf dem Bild, bitte ebenfalls aufnehmen, Typ passend wählen):
Format je Zeile: Wochentag, Beginn, Ende, Titel
keine

Gib zuerst das vollständige JSON in einem einzigen Codeblock aus, danach höchstens eine kurze Liste mit Unklarheiten.
```

---

Beispiel für Zusatztermine (statt „keine“):

```text
Dienstag, 16:00, 17:00, Nachhilfe
Samstag, 09:00, 13:00, Arbeit
```

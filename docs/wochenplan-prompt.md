# Prompt: Stundenplan-Foto → Kronos-Wochenplan

Diesen Text zusammen mit einem Foto oder Screenshot des Stundenplans in einen KI-Chat geben. Unten bei „Zusatztermine“ die eigenen weiteren Termine eintragen (oder „keine“ stehen lassen). Die Antwort als Datei mit der Endung `.json` speichern und in Kronos unter Optionen → Tagesplan → Wochenplan laden. Oder das JSON aus dem Chat kopieren bzw. teilen und im Teilen-Menü Kronos wählen.

---

```text
Erstelle aus dem beigefügten Stundenplan-Bild eine JSON-Datei für die App „Kronos“.

Format (genau so, keine weiteren Felder; "zeitraum" und "daten" nur, wenn es solche Angaben gibt):
{"version":3,"zeitraum":{"von":"JJJJ-MM-TT","bis":"JJJJ-MM-TT"},"wochenplan":{"mo":[],"di":[],"mi":[],"do":[],"fr":[],"sa":[],"so":[]},"daten":{}}

Jeder Tag ist eine Liste von Terminen in dieser Form:
{"von":"HH:MM","bis":"HH:MM","titel":"...","ort":"...","typ":"..."}

Regeln für die Felder:
- "von" und "bis" im 24-Stunden-Format mit zwei Stellen, z. B. "08:00". "bis" liegt nach "von".
- "typ" ist genau einer dieser Werte: "uni", "pause", "mensa", "nachhilfe".
- "titel": Name der Veranstaltung, so wie er im Plan steht (gern sinnvoll abgekürzt). Bei "pause" und "mensa" weglassen.
- "ort": Raum oder Ort, falls im Plan angegeben, sonst weglassen.

So baust du jeden Tag auf:
1. Jede Vorlesung, Übung, jedes Seminar oder Tutorium aus dem Bild ist ein Termin mit "typ":"uni".
2. Liegen zwischen dem Ende eines Termins und dem Beginn des nächsten genau 15 Minuten, trage diese 15 Minuten als Termin mit "typ":"pause" ein. Andere Lücken bleiben frei.
3. Mensa: Füge an jedem Tag mit Uni-Terminen genau einen Termin mit "typ":"mensa" und genau 45 Minuten Länge ein:
   - direkt nach der letzten Uni-Veranstaltung, die vor 14:00 endet,
   - oder, wenn dort keine 45 Minuten frei sind, in der längsten freien Lücke zwischen 11:00 und 14:30.
   Ist nirgends Platz für 45 Minuten, lass die Mensa an diesem Tag weg und nenne den Tag unter dem JSON.
4. Zusatztermine (unten) übernimmst du mit passendem Typ: Nachhilfe als "nachhilfe", Lehrveranstaltungen als "uni". Zusatztermine, die zu keinem der vier Typen passen (z. B. Arbeit), lässt du weg und nennst sie unter dem JSON.
5. Termine eines Tages dürfen sich nicht überschneiden. Überschneiden sich zwei, behalte den Zusatztermin bzw. den, der wichtiger aussieht, und nenne den anderen unter dem JSON.
6. Tage ohne Termine bleiben leere Listen [].
7. Termine, die jede Woche gleich stattfinden, kommen in "wochenplan". Termine an einem einzelnen Datum (z. B. Prüfung, Blockveranstaltung) kommen unter "daten" mit dem Datum als Schlüssel ("JJJJ-MM-TT") und einer Liste von Terminen. Fällt an einem Datum alles aus (Feiertag, vorlesungsfrei), trage es als {"modus":"ersetzen","notiz":"..."} ein, Zeiträume als "JJJJ-MM-TT bis JJJJ-MM-TT". Steht im Plan, von wann bis wann das Semester läuft, trage es als "zeitraum" ein.
8. Wenn etwas im Bild nicht lesbar ist, rate nicht: lass den Termin weg und nenne ihn unter dem JSON.
9. Nur wenn unten Aufgaben stehen, ergänze neben "wochenplan" das Feld "aufgaben" (Liste), sonst lass es weg. Jede Aufgabe: {"titel":"...","stufe":"leicht|mittel|schwer","wann":"taeglich|wochentage|einmal|laenger"}. Dazu je nach "wann": "einmal" braucht "datum"; "wochentage" braucht "tage" (aus "mo","di","mi","do","fr","sa","so"); "taeglich" und "wochentage" dürfen "von", "bis" und "ausser" (Liste von Daten) haben; "laenger" braucht "von" (Beginn) und darf "dauer" (1–28 Tage) oder "woche":true, "anzahl" (1–20) und "wiederholen" haben. Optional "uhrzeit":"HH:MM". Daten als "JJJJ-MM-TT". Keine anderen Felder, keine erfundenen Aufgaben.

Zusatztermine (nicht auf dem Bild, bitte ebenfalls aufnehmen):
Format je Zeile: Wochentag oder Datum, Beginn, Ende, Titel
keine

Aufgaben (To-dos für die App, keine Termine):
keine

Gib zuerst das vollständige JSON in einem einzigen Codeblock aus, danach höchstens eine kurze Liste mit Unklarheiten.
```

---

Beispiel für Zusatztermine (statt „keine“):

```text
Dienstag, 16:00, 17:00, Nachhilfe
Donnerstag, 18:00, 19:30, Nachhilfe Mathe
2027-02-15, 09:00, 11:00, Prüfung Analysis
```

Eigene Tagesvorlagen (`"vorlage"`, ein kompletter Tagesplan für einen Wochentag) erzeugt dieser Prompt nicht. Sie lassen sich von Hand ergänzen, siehe [wochenplan-format.md](wochenplan-format.md). Dort kann jeder Vorlage-Block das optionale Feld `"wecker": true` bekommen (Standard `false`): dann klingelt der Wecker am Ende des Blocks, z. B. nach einem Nap. Außerdem kann ein Tag ein Objekt `"abend"` mit `ab`, `standard` und benannten `varianten` (z. B. `zuhause`, `mensa`) bekommen: Ab `ab` gelten dann die Blöcke der in der App gewählten Variante. Einzelne Daten haben dieselben Möglichkeiten (`termine`, `vorlage`, `abend`) plus `modus`, `wie` und `notiz`, siehe dort.

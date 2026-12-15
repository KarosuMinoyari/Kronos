# Auftrag: Küche-Umbau (von Oscar, noch nicht gebaut)

Stand: Basis ist 1.42.0. Dies ist die Rohfassung von Oscars Wünschen, damit eine neue Sitzung ohne Rückfrage anfangen kann. Nach dem Bauen: Version erhöhen (MINOR), CLAUDE.md-Zusammenfassung aktualisieren, diese Datei löschen oder als „erledigt“ markieren.

## 1. Snack-Knopf rund, Küchenfunktion abschaltbar
- Der Snack-Knopf („+ Snack“) soll **unten rechts** sitzen und **rund** sein.
- Die gesamte Küchenfunktion ist **abschaltbar**: erster Schalter auf der Küchenseite in den Optionen (Optionen → Küche).

## 2. Kamera-Knopf im Vorrat (Bon-Scan)
- Auf der Vorratsseite rechts unten ein runder Knopf mit Kamera-Symbol.
- Öffnet die Kamera und startet die Kassenbon-Erkennung (Wort- und Zahlenerkennung). Es ist egal, ob die Erkennung dauernd läuft oder erst nach dem Foto aktiv wird.
- Nach dem Foto erscheint **für jede erkannte Ware eine Karteikarte**, per Wischen (wie Tinder) bestätigen; sind die Angaben falsch, durch Antippen direkt bearbeiten.
- Vorhanden: `ui/CameraCapture.kt`, `ui/Scanner.kt`, `logic/ReceiptOcr.kt`, `ui/ReceiptCards.kt` (Karteikarten). Der Knopf ersetzt/ergänzt „Foto: Kassenbon“ im Einkaufslisten-Bon-Eintrag.

## 3. Auswärts essen: nur Name, Foto, Gewicht, Preis
- Beim Essen auswärts wird nur der **Name des Gerichts** eingegeben.
- Nährwerte kommen **nur aus dem Foto**, wenn eines vorhanden ist. Ohne Foto werden nur Name, Gewicht und Preis gespeichert (keine Kalorien-/Nährwertfelder mehr von Hand, keine Schätzung aus kcal).

## 4. Küchen-Dashboard: Gerichte und Snacks des Tages
- Auf der Übersicht (Küche-Dashboard) steht die **Liste der Gerichte und Snacks von heute**.
- Antippen eines Eintrags öffnet die Bearbeitung mit allen Werten (vorhanden: Verlauf-Editor in `ui/MealHistory.kt`, kann wiederverwendet werden).

## 5. Online-Schätzung per Knopfdruck (Ausnahme von der Lokal-Regel)
- Auf dem Küchen-Dashboard ein Knopf, der **auf Knopfdruck** die Lokal-Regel kurz aufhebt, um aus einer **Online-Datenbank** Nährwerte für **Auswärts-Gerichte** zu schätzen (anhand des Namens, siehe Punkt 3 und 6).
- Selbst gekochte Gerichte: Nährwerte **über die Zutaten berechnen**, dabei **immer etwas mehr Kalorien** für Kochöl o. Ä. aufschlagen.
- Zu klären beim Bauen: welche Datenbank (kostenlos, ohne Konto/Schlüssel, z. B. Open Food Facts / USDA), nur Netz auf Knopfdruck, nie im Hintergrund. In CLAUDE.md die Netz-Regel entsprechend ergänzen (INTERNET wird dann nicht mehr nur für Updates genutzt). Es werden nur Gerichtname/Suchbegriff gesendet, keine persönlichen Daten.

## 6. Netzdiagramm: echte Schätzwerte statt Raten
- Das Netzdiagramm soll sich nach **fundierten Schätzwerten** richten, nicht nach geratenen Werten aus Kalorien und Gewicht.
- Auslöser: Heute eine Pizza Margherita gegessen, App meldete 40 % des Wochenbedarfs an Vitamin B12. Das Programm kannte nur Gewicht und kcal, nicht dass es Pizza Margherita war.
- Folge: Auswärts-Nährwerte kommen aus Foto (Punkt 3) oder aus der Online-Schätzung per Name (Punkt 5). **Ohne Daten keine erfundenen Nährwerte**: Auswärts-Essen ohne Foto/Schätzung trägt nur Kalorien (falls bekannt) bei, nicht die Mikronährstoffe (`awayNutrients` in `logic/NutritionScan.kt` entfällt oder wird ersetzt).

## 7. „Zutat hinzufügen“ vereinfachen, runder Knopf
- Auf der Vorratsseite ein **runder „+“-Knopf**, **gegenüber** vom Kamera-Knopf (also unten links, Kamera unten rechts).
- Der Dialog hat nur: ein Feld **Name**, darunter nebeneinander **Preis** und **Anzahl (Menge)**. Sonst nichts (Einheit, Kategorie, Mindestmenge usw. nicht mehr im Hinzufügen-Dialog; im Editor bestehender Zutaten bleiben sie).

## 8. Währung wählbar
- In den Optionen soll die **Währung auswählbar** sein. Bisher zeigt die App überall „€“ (auch beim Budget); alle Stellen auf eine zentrale Einstellung umstellen.

## Hinweise zur Reihenfolge (Vorschlag)
1. Schalter Küche an/aus + runder Snack-Knopf (1)
2. Vorrat: Kamera- und Plus-Knopf, einfacher Zutat-Dialog (2, 7)
3. Auswärts-Eingabe vereinfachen, Netzdiagramm ohne Raten (3, 6)
4. Tages-Liste auf dem Dashboard (4)
5. Währung (8)
6. Online-Schätzung (5), größter Punkt, zuletzt

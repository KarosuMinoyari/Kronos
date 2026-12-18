# Credits: Texturen der Sperrbildschirm-Effekte

Alle Dateien liegen in der APK (`app/src/main/res/drawable-nodpi/`), die App lädt nichts aus dem Netz. Nur CC0 (gemeinfrei, kommerzielle Nutzung ohne Namensnennung erlaubt). Umgewandelt mit ffmpeg nach WebP (auf Schwarz gelegt, Graustufen, zugeschnitten, verkleinert, zu waagerechten Sheets zusammengesetzt); die App färbt sie zur Laufzeit in der Akzentfarbe ein und überlagert additiv.

Seit 1.30.0 haben alle Texturen einen echten Alpha-Kanal (vorher deckendes Schwarz, das in der Effekt-Ebene als schwarzes Rechteck sichtbar war): Alpha = hellster Farbkanal, Farbe entsprechend aufgehellt (gleiche Wirkung beim additiven Zeichnen, Schwarz ganz durchsichtig). Sprite-Sheets sind jetzt PNG (RGBA) und an den Bildrändern auf Alpha 0 ausgeblendet (Blitz-Bahnen nur oben/unten, damit sie nahtlos aneinander anschließen), Eis bleibt WebP mit Alpha. Geprüft in `EffectTextureAlphaTest`. Quellen und Lizenzen unverändert.

| Datei | Verwendet für | Quelle (Dateien) | Autor | Link | Lizenz |
|---|---|---|---|---|---|
| `fx_fire_particles.png` (5 × 192², 57 KB) | „Flammen“: aufsteigende Feuerpartikel | Particle Pack: `flame_01.png`–`flame_04.png`, `fire_01.png` | Kenney Vleugels (Kenney.nl) | https://opengameart.org/content/particle-pack-80-sprites (auch https://kenney.nl/assets/particle-pack) | CC0 1.0 (https://creativecommons.org/publicdomain/zero/1.0/) |
| `fx_bolt_strip.png` (3 Bahnen à 512×128 untereinander, 79 KB) | „Blitze“: feste Blitz-Bahn rundherum, vom Puls aufgehellt | Particle Pack: `spark_07.png`, `spark_05.png` und `spark_06.png` (gedreht) | Kenney Vleugels | wie oben | CC0 1.0 |
| `fx_dot.png` (64², 2 KB) | „Frost“: glitzernde Lichtpunkte, „Flammen“: kleine Funken | Particle Pack: `circle_05.png` | Kenney Vleugels | wie oben | CC0 1.0 |
| `fx_ice.webp` (512², 140 KB) | „Frost“: Eisschicht am Rand (gekachelt) | ambientCG „Ice 002“, `Ice002_1K-JPG_Color.jpg` | ambientCG (Lennart Demes) | https://ambientcg.com/view?id=Ice002 | CC0 1.0 (https://docs.ambientcg.com/license/) |
| `fx_ice_glint.webp` (512², 136 KB) | „Frost“: wandernde Glanzebene | ambientCG „Ice 001“, `Ice001_1K-JPG_Color.jpg` | ambientCG (Lennart Demes) | https://ambientcg.com/view?id=Ice001 | CC0 1.0 |
| `fx_ice_fine.webp` (512², 108 KB) | „Frost“: feine Kristalle (halb so groß gekachelt) | ambientCG „Ice 003“, `Ice003_1K-JPG_Color.jpg` | ambientCG (Lennart Demes) | https://ambientcg.com/view?id=Ice003 | CC0 1.0 |

Selbst gezeichnet (keine passende freie Textur): „Wellen“ (weiche Schichten, sollte den bisherigen Look behalten) und „Glitch“ (Farbversatz-Streifen). Bei „Frost“ sind Eisgrenze und Lichtreflexe Verläufe.

Nicht mehr genutzt: `fx_flame_sheet.webp` (Kenney `flame_05/06`), `fx_star.webp` (Kenney `star_01`), beide bis 1.25.0; `fx_bolts.webp` (Kenney `spark_05–07`), `fx_bursts.webp` (Kenney `spark_01–04`), beide nur in 1.26.0.

# Texterkennung (seit 1.41.0)

Lokal, ohne Netz: Tesseract OCR (Apache-2.0, https://github.com/tesseract-ocr/tesseract) über Tesseract4Android (Apache-2.0, https://github.com/adaptech-cz/tesseract4android, bezogen über JitPack). Sprachmodell `app/src/main/assets/tessdata/deu.traineddata` aus tessdata_fast (Apache-2.0, https://github.com/tesseract-ocr/tessdata_fast). Die Kalorien-Spalte der Nährwerttabelle (seit 1.40.0) sind eigene grobe Werte nach USDA FoodData Central.

# Kamera (seit 1.42.0)

Eigene Aufnahme-Ansicht mit CameraX (Apache-2.0, https://developer.android.com/jetpack/androidx/releases/camera). Läuft lokal, das Foto bleibt im Speicher und wird nicht gespeichert.

# Nährwerttabelle

`app/src/main/res/raw/naehrwerte.csv` (seit 1.33.0, rund 70 gängige Zutaten, Werte je 100 g: Eiweiß, Ballaststoffe, Vitamin C, Eisen, Calcium, Magnesium, Vitamin A, Vitamin B12, Kalium; Gramm je Stück). Eigene Zusammenstellung grober, gerundeter Richtwerte, orientiert an USDA FoodData Central (U.S. Department of Agriculture, Agricultural Research Service; https://fdc.nal.usda.gov/, gemeinfrei bzw. CC0 1.0, https://fdc.nal.usda.gov/data-documentation/ unter „Data Use“). Keine Werte aus lizenzierten Tabellen (z. B. Bundeslebensmittelschlüssel). Nicht einzeln gegen die Quelle geprüft, daher nur grobe Orientierung, keine Ernährungsberatung. Standard-Tagesrichtwerte in `logic/Nutrition.kt` (`Nutrient.dailyDefault`) sind gerundete allgemeine Werte für Erwachsene und in den Optionen änderbar.

# Weltkarte (seit 1.52.0)

Länderflächen der Karte von Natural Earth (gemeinfrei, https://www.naturalearthdata.com/about/terms-of-use/), umgewandelt wie in `docs/karte-daten.md` beschrieben. Ein optionales Kartenbild (MBTiles) wählt der Nutzer selbst; dessen Quellenangabe (Metadatum `attribution`) steht unten auf der Karte.

Online-Karte (seit 1.53.0, nur mit Schalter): Kacheln von tile.openstreetmap.org, © OpenStreetMap-Mitwirkende (Daten ODbL, Kacheln CC BY-SA), Quellenangabe unten links auf der Karte. Nutzung nach https://operations.osmfoundation.org/policies/tiles/ (eigener User-Agent „KronosTagesplan/<Version>“, nur der angesehene Ausschnitt, kein Vorausladen, Zwischenspeicher 7 Tage). CARTO-Basiskarten wurden geprüft und verworfen: sie verlangen seit Kurzem einen API-Schlüssel.

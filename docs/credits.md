# Credits: Texturen der Sperrbildschirm-Effekte

Alle Dateien liegen in der APK (`app/src/main/res/drawable-nodpi/`), die App lädt nichts aus dem Netz. Nur CC0 (gemeinfrei, kommerzielle Nutzung ohne Namensnennung erlaubt). Umgewandelt mit ffmpeg nach WebP (auf Schwarz gelegt, Graustufen, zugeschnitten, verkleinert, zu waagerechten Sheets zusammengesetzt); die App färbt sie zur Laufzeit in der Akzentfarbe ein und überlagert additiv.

| Datei | Verwendet für | Quelle (Dateien) | Autor | Link | Lizenz |
|---|---|---|---|---|---|
| `fx_fire_particles.webp` (5 × 192², 7 KB) | „Flammen“: aufsteigende Feuerpartikel | Particle Pack: `flame_01.png`–`flame_04.png`, `fire_01.png` | Kenney Vleugels (Kenney.nl) | https://opengameart.org/content/particle-pack-80-sprites (auch https://kenney.nl/assets/particle-pack) | CC0 1.0 (https://creativecommons.org/publicdomain/zero/1.0/) |
| `fx_bolt_strip.webp` (3 Bahnen à 512×128 untereinander, 11 KB) | „Blitze“: feste Blitz-Bahn rundherum, vom Puls aufgehellt | Particle Pack: `spark_07.png`, `spark_05.png` und `spark_06.png` (gedreht) | Kenney Vleugels | wie oben | CC0 1.0 |
| `fx_dot.webp` (64², < 1 KB) | „Frost“: glitzernde Lichtpunkte, „Flammen“: kleine Funken | Particle Pack: `circle_05.png` | Kenney Vleugels | wie oben | CC0 1.0 |
| `fx_ice.webp` (512², 32 KB) | „Frost“: Eisschicht am Rand (gekachelt) | ambientCG „Ice 002“, `Ice002_1K-JPG_Color.jpg` | ambientCG (Lennart Demes) | https://ambientcg.com/view?id=Ice002 | CC0 1.0 (https://docs.ambientcg.com/license/) |
| `fx_ice_glint.webp` (512², 30 KB) | „Frost“: wandernde Glanzebene | ambientCG „Ice 001“, `Ice001_1K-JPG_Color.jpg` | ambientCG (Lennart Demes) | https://ambientcg.com/view?id=Ice001 | CC0 1.0 |
| `fx_ice_fine.webp` (512², 22 KB) | „Frost“: feine Kristalle (halb so groß gekachelt) | ambientCG „Ice 003“, `Ice003_1K-JPG_Color.jpg` | ambientCG (Lennart Demes) | https://ambientcg.com/view?id=Ice003 | CC0 1.0 |

Selbst gezeichnet (keine passende freie Textur): „Wellen“ (weiche Schichten, sollte den bisherigen Look behalten) und „Glitch“ (Farbversatz-Streifen). Bei „Frost“ sind Eisgrenze und Lichtreflexe Verläufe.

Nicht mehr genutzt: `fx_flame_sheet.webp` (Kenney `flame_05/06`), `fx_star.webp` (Kenney `star_01`), beide bis 1.25.0; `fx_bolts.webp` (Kenney `spark_05–07`), `fx_bursts.webp` (Kenney `spark_01–04`), beide nur in 1.26.0.

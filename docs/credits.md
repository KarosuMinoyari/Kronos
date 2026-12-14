# Credits: Texturen der Sperrbildschirm-Effekte

Alle Dateien liegen in der APK (`app/src/main/res/drawable-nodpi/`), die App lädt nichts aus dem Netz. Nur CC0 (gemeinfrei, kommerzielle Nutzung ohne Namensnennung erlaubt). Umgewandelt mit ffmpeg nach WebP (auf Schwarz gelegt, Graustufen, zugeschnitten, verkleinert, zu waagerechten Sheets zusammengesetzt); die App färbt sie zur Laufzeit in der Akzentfarbe ein und überlagert additiv.

| Datei | Verwendet für | Quelle (Dateien) | Autor | Link | Lizenz |
|---|---|---|---|---|---|
| `fx_fire_particles.webp` (5 × 192², 7 KB) | „Flammen“: aufsteigende Feuerpartikel | Particle Pack: `flame_01.png`–`flame_04.png`, `fire_01.png` | Kenney Vleugels (Kenney.nl) | https://opengameart.org/content/particle-pack-80-sprites (auch https://kenney.nl/assets/particle-pack) | CC0 1.0 (https://creativecommons.org/publicdomain/zero/1.0/) |
| `fx_bolts.webp` (3 × 128×512, 11 KB) | „Blitze“: Blitzbahnen | Particle Pack: `spark_05.png`, `spark_06.png`, `spark_07.png` (gedreht) | Kenney Vleugels | wie oben | CC0 1.0 |
| `fx_bursts.webp` (4 × 192², 6 KB) | „Blitze“: Entladung am Kopf der Bahn | Particle Pack: `spark_01.png`–`spark_04.png` | Kenney Vleugels | wie oben | CC0 1.0 |
| `fx_dot.webp` (64², < 1 KB) | „Frost“: glitzernde Lichtpunkte | Particle Pack: `circle_05.png` | Kenney Vleugels | wie oben | CC0 1.0 |
| `fx_ice.webp` (512², 32 KB) | „Frost“: Eisschicht am Rand (gekachelt) | ambientCG „Ice 002“, `Ice002_1K-JPG_Color.jpg` | ambientCG (Lennart Demes) | https://ambientcg.com/view?id=Ice002 | CC0 1.0 (https://docs.ambientcg.com/license/) |
| `fx_ice_glint.webp` (512², 30 KB) | „Frost“: wandernde Glanzebene | ambientCG „Ice 001“, `Ice001_1K-JPG_Color.jpg` | ambientCG (Lennart Demes) | https://ambientcg.com/view?id=Ice001 | CC0 1.0 |

Selbst gezeichnet (keine passende freie Textur): „Wellen“ (weiche Schichten, sollte den bisherigen Look behalten) und „Glitch“ (Farbversatz-Streifen). Bei „Frost“ sind Eisgrenze und Lichtreflexe Verläufe.

Bis 1.25.0 genutzt, seit 1.26.0 entfernt: `fx_flame_sheet.webp` (Kenney `flame_05/06`), `fx_star.webp` (Kenney `star_01`).

# Weltkarte der Karte (seit 1.52.0)

Die eingebaute Weltkarte (`app/src/main/res/raw/welt_110m.bin`, 59 KB, und `welt_50m.bin`, 426 KB) sind die Länderflächen von **Natural Earth** (Admin 0 – Countries, Maßstab 1:110 Mio. und 1:50 Mio.), gemeinfrei (https://www.naturalearthdata.com/about/terms-of-use/). Quelle der GeoJSON-Dateien: https://github.com/nvkelso/natural-earth-vector (`geojson/ne_110m_admin_0_countries.geojson`, `geojson/ne_50m_admin_0_countries.geojson`). Die App lädt nichts nach.

Umgewandelt mit dem Skript unten (`python -I convert.py ne_50m.geojson welt_50m.bin`): nur die Außenkontur jeder Fläche (Enklaven wie Lesotho sind eigene Flächen), alle Konturen gleich herum (die App füllt mit NonZero, dadurch keine Löcher), vorab in Web Mercator × 2^24 umgerechnet, Punkte als Abstände (Zickzack-Varint). Leser: `decodeWorld` in `logic/WorldMap.kt`, geprüft in `PlacesTest.weltkarte_istLesbar`.

```python
import json, math, struct, sys
src, dst = sys.argv[1], sys.argv[2]
Q = 1 << 24
def merc(lon, lat):
    lat = max(-85.05112878, min(85.05112878, lat))
    x = (lon + 180.0) / 360.0
    s = math.sin(math.radians(lat))
    y = 0.5 - math.log((1 + s) / (1 - s)) / (4 * math.pi)
    return min(Q - 1, max(0, round(x * Q))), min(Q - 1, max(0, round(y * Q)))
def varint(n, out):
    while True:
        b = n & 0x7F; n >>= 7
        if n: out.append(b | 0x80)
        else: out.append(b); return
def zz(n): return (n << 1) ^ (n >> 63)
data = json.load(open(src, encoding='utf-8'))
polys = []
for f in data['features']:
    g = f['geometry']
    parts = g['coordinates'] if g['type'] == 'MultiPolygon' else [g['coordinates']]
    for p in parts:
        rings = []
        for r in p[:1]:  # nur die Außenkontur: Enklaven (Lesotho, San Marino) sind eigene Flächen
            pts = []
            for lon, lat, *_ in r:
                q = merc(lon, lat)
                if not pts or pts[-1] != q: pts.append(q)
            if len(pts) > 1 and pts[0] == pts[-1]: pts.pop()
            if len(pts) >= 3:
                area = sum(pts[i][0] * pts[(i + 1) % len(pts)][1] - pts[(i + 1) % len(pts)][0] * pts[i][1] for i in range(len(pts)))
                if area < 0: pts.reverse()  # alle gleich herum: NonZero füllt Überlappungen, keine Löcher
                rings.append(pts)
        if rings: polys.append(rings)
out = bytearray(b'KWM1')
varint(len(polys), out)
npts = 0
for rings in polys:
    varint(len(rings), out)
    for r in rings:
        varint(len(r), out); npts += len(r)
        px, py = 0, 0
        for x, y in r:
            varint(zz(x - px), out); varint(zz(y - py), out); px, py = x, y
open(dst, 'wb').write(out)
print(dst, len(polys), 'polys', npts, 'points', len(out), 'bytes')
```

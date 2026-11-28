#!/usr/bin/env python3
"""
Builds feature/stats/src/main/assets/world_110m.bin from Natural Earth 1:110m land (public domain).

Format (big-endian): int32 ringCount, then per ring: int32 pointCount, pointCount x (int16 lon*100, int16 lat*100).
Hundredths of a degree (~1 km) is far finer than 1:110m source accuracy.

Usage: python3 tools/reference/build_world_map.py
"""
import json, os, struct, urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
URL = "https://raw.githubusercontent.com/nvkelso/natural-earth-vector/master/geojson/ne_110m_land.geojson"
CACHE = os.path.join(ROOT, "tools/reference/cache/ne_110m_land.geojson")
OUT = os.path.join(ROOT, "feature/stats/src/main/assets/world_110m.bin")

if not os.path.exists(CACHE):
    os.makedirs(os.path.dirname(CACHE), exist_ok=True)
    with urllib.request.urlopen(URL, timeout=120) as r, open(CACHE, "wb") as f:
        f.write(r.read())
with open(CACHE) as f:
    gj = json.load(f)

rings = []
for feat in gj["features"]:
    g = feat["geometry"]
    polys = g["coordinates"] if g["type"] == "MultiPolygon" else [g["coordinates"]]
    for poly in polys:
        rings.append(poly[0])  # outer ring only; 110m land has no meaningful holes

os.makedirs(os.path.dirname(OUT), exist_ok=True)
with open(OUT, "wb") as f:
    f.write(struct.pack(">i", len(rings)))
    pts = 0
    for ring in rings:
        f.write(struct.pack(">i", len(ring)))
        for lon, lat in ring:
            f.write(struct.pack(">hh", round(lon * 100), round(lat * 100)))
        pts += len(ring)
print(f"rings={len(rings)} points={pts} -> {OUT} ({os.path.getsize(OUT)//1024} KiB)")

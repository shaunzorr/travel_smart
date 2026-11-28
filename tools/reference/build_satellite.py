#!/usr/bin/env python3
"""
Builds core/ui/src/main/assets/world_satellite.jpg: NASA Blue Marble (shaded relief + bathymetry)
from NASA GIBS, EPSG:4326 (equirectangular, same projection as the app's map), level 3 =
10x5 tiles of 512 px = 5120x2560 for the whole world (~7.8 km/px at the equator).

NASA imagery is public domain (credit: NASA Earth Observatory / GIBS).
Usage: tools/reference/.venv/bin/pip install pillow && tools/reference/.venv/bin/python tools/reference/build_satellite.py
"""
import io, os, urllib.request
from PIL import Image

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
BASE = "https://gibs.earthdata.nasa.gov/wmts/epsg4326/best/BlueMarble_ShadedRelief_Bathymetry/default/2004-08-01/500m/3/{row}/{col}.jpeg"
CACHE = os.path.join(ROOT, "tools/reference/cache/gibs")
OUT = os.path.join(ROOT, "core/ui/src/main/assets/world_satellite.jpg")
COLS, ROWS, TILE = 10, 5, 512

os.makedirs(CACHE, exist_ok=True)
world = Image.new("RGB", (COLS * TILE, ROWS * TILE))
for r in range(ROWS):
    for c in range(COLS):
        path = os.path.join(CACHE, f"l3_{r}_{c}.jpg")
        if not os.path.exists(path):
            with urllib.request.urlopen(BASE.format(row=r, col=c), timeout=60) as resp, open(path, "wb") as f:
                f.write(resp.read())
        world.paste(Image.open(path).convert("RGB"), (c * TILE, r * TILE))
os.makedirs(os.path.dirname(OUT), exist_ok=True)
# Baseline (non-progressive) JPEG: Android's BitmapRegionDecoder needs it.
world.save(OUT, "JPEG", quality=80, optimize=True, progressive=False)
print(f"{world.size} -> {OUT} ({os.path.getsize(OUT)//1024} KiB)")

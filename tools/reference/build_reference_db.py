#!/usr/bin/env python3
"""
Builds core/database/src/main/assets/reference.db.

  * Airports: OurAirports (public domain) airports.csv, filtered to airports with an IATA code
    that are large/medium, or small with scheduled service.
  * Time zones: OurAirports has none, so each airport's IANA zone is resolved offline from its
    coordinates with `timezonefinder` (timezone-boundary-builder polygons).
  * Aircraft types: tools/reference/aircraft_types.csv (hand curated).

Table DDL is taken verbatim from Room's exported schema JSON so the asset always matches
what Room validates at runtime. Re-run after changing ReferenceEntities.kt and bump
ReferenceDatabase.VERSION.

Usage:  python3 -m venv tools/reference/.venv && tools/reference/.venv/bin/pip install timezonefinder
        tools/reference/.venv/bin/python tools/reference/build_reference_db.py
"""
import csv
import io
import json
import os
import sqlite3
import sys
import urllib.request

ROOT = os.path.dirname(os.path.dirname(os.path.dirname(os.path.abspath(__file__))))
SCHEMA_DIR = os.path.join(ROOT, "core/database/schemas/dev.waypoint.core.database.reference.ReferenceDatabase")
OUT = os.path.join(ROOT, "core/database/src/main/assets/reference.db")
AIRCRAFT_CSV = os.path.join(ROOT, "tools/reference/aircraft_types.csv")
AIRPORTS_URL = "https://raw.githubusercontent.com/davidmegginson/ourairports-data/main/airports.csv"
CACHE = os.path.join(ROOT, "tools/reference/cache/airports.csv")
SIZE = {"large_airport": 3, "medium_airport": 2, "small_airport": 1}


def load_schema():
    versions = sorted(int(f.split(".")[0]) for f in os.listdir(SCHEMA_DIR) if f.endswith(".json"))
    with open(os.path.join(SCHEMA_DIR, f"{versions[-1]}.json")) as f:
        return json.load(f)["database"]


def fetch_airports():
    if not os.path.exists(CACHE):
        os.makedirs(os.path.dirname(CACHE), exist_ok=True)
        with urllib.request.urlopen(AIRPORTS_URL, timeout=120) as r, open(CACHE, "wb") as out:
            out.write(r.read())
    with open(CACHE, encoding="utf-8") as f:
        return list(csv.DictReader(f))


def main():
    from timezonefinder import TimezoneFinder

    schema = load_schema()
    if os.path.exists(OUT):
        os.remove(OUT)
    db = sqlite3.connect(OUT)
    for entity in schema["entities"]:
        db.execute(entity["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
        for index in entity.get("indices", []):
            db.execute(index["createSql"].replace("${TABLE_NAME}", entity["tableName"]))
    db.execute(f"PRAGMA user_version = {schema['version']}")

    tf = TimezoneFinder(in_memory=True)
    rows, skipped = [], 0
    for a in fetch_airports():
        iata = (a["iata_code"] or "").strip().upper()
        kind = a["type"]
        if not iata or len(iata) != 3 or kind not in SIZE:
            continue
        if kind == "small_airport" and a["scheduled_service"] != "yes":
            continue
        lat, lon = float(a["latitude_deg"]), float(a["longitude_deg"])
        tz = tf.timezone_at(lng=lon, lat=lat) or tf.closest_timezone_at(lng=lon, lat=lat)
        if not tz:
            skipped += 1
            continue
        icao = (a.get("icao_code") or a.get("gps_code") or "").strip().upper() or None
        if icao and len(icao) != 4:
            icao = None
        rows.append((a["ident"], iata, icao, a["name"], a["municipality"] or None, a["iso_country"], lat, lon, tz, SIZE[kind]))

    db.executemany(
        "INSERT OR REPLACE INTO airports (ident, iata, icao, name, city, country_code, latitude, longitude, time_zone, size) "
        "VALUES (?,?,?,?,?,?,?,?,?,?)",
        rows,
    )
    with open(AIRCRAFT_CSV) as f:
        types = [(r["icao_code"], r["name"], r["manufacturer"], r["layout"], int(r["is_widebody"])) for r in csv.DictReader(f)]
    db.executemany("INSERT INTO aircraft_types (icao_code, name, manufacturer, layout, is_widebody) VALUES (?,?,?,?,?)", types)
    db.commit()
    db.execute("VACUUM")
    db.close()
    print(f"airports={len(rows)} skipped_no_tz={skipped} aircraft_types={len(types)} -> {OUT} ({os.path.getsize(OUT)//1024} KiB)")


if __name__ == "__main__":
    sys.exit(main())

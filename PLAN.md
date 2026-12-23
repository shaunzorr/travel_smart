# Waypoint — Plan & technical decisions

Personal, local-only Android flight tracker. No backend, no accounts, no cloud. The only
network traffic is the app calling FlightAware AeroAPI directly with the user's own key.

**Status: Phases 1–3 built**, plus past-flight logging. See [§7](#7-phase-1-summary) and [§8](#8-phases-2--3-summary).

---

## 1. Blunt review of the brief: what's wrong or missing

| # | Brief says | Reality / what I did |
|---|---|---|
| 1 | Airports "from OurAirports … (… tz)" | **OurAirports has no time-zone column.** Zones are resolved offline at build time from coordinates with `timezonefinder` (tools/reference/build_reference_db.py). A runtime alias table covers devices whose tzdata predates renames (`Europe/Kyiv`, `America/Nuuk`…). |
| 2 | `BOARDING` event | **AeroAPI does not report boarding.** The event type exists (future providers may set it) but AeroAPI will never trigger it. The Phase 2 "boarding soon" reminder has to be time-based. |
| 3 | Poll daily when > 7 days out | AeroAPI `/flights/{ident}` only covers ~2 days ahead. Beyond 48 h the app uses `/schedules`, which is **timetable-only**: no gates, tail or inbound. Daily polling 3 weeks out buys you retime detection and not much else. Kept as specified, but it's the first thing to cut if money gets tight. |
| 4 | Live service "stops at actual departure or **scheduled** departure + 30 min" | With a 2-hour delay that kills tracking exactly when it matters. It stops at actual departure, or **latest expected** departure + 30 min. |
| 5 | Inbound warning when inbound ETA + turnaround > **scheduled** departure | Compared against the **current expected** departure instead. Once the airline has published the delay, re-warning you about it is noise. Re-fires only if the projected delay grows by ≥ the delay threshold. |
| 6 | `diffSnapshots(prev, next)` with "delay events on ≥ 10 min change" | A pure prev/next comparison **misses creep**: 5 + 5 + 5 min never crosses 10. The function also takes a `TrackingBaseline` (what the user was last told), persisted per flight. `diffSnapshots(prev, next)` still works and defaults the baseline to `prev`. |
| 7 | "Departs in 2h 14m" live notification "updates live" | Updating text every minute would mean waking every minute. The countdown is a **system chronometer** counting down to departure (ticks with zero wakeups), and the text (gate, status, seat) refreshes on each 10-min poll. |
| 8 | Registration change → `AIRCRAFT_SWAP` (implied) | Tail numbers get assigned and reassigned routinely. **Only an aircraft *type* change is a swap.** A registration change is stored but doesn't notify. |
| 9 | Baggage belt via AeroAPI | AeroAPI's `baggage_claim` is good in the US and patchy elsewhere. Expect it to be **missing at PER/MNL** most of the time. The 5-min/30-min belt polling then just spends ~6 calls for nothing. Same story for gates at non-US airports: AeroAPI relies on airline feeds. Flighty fuses multiple sources and this app has one. Don't expect Flighty-level gate coverage. |
| 10 | Seat type "derived from seat letter + aircraft layout" | The bundled table holds the *typical economy* layout, and airlines letter seats differently (787 3-3-3 is often ABC DFG HJK). Inference is right for most narrowbody seats and some widebody ones. It's marked "inferred" and the user can override. |
| 11 | EncryptedSharedPreferences **or** Tink | `security-crypto` (EncryptedSharedPreferences) is deprecated. **Tink AEAD with an Android Keystore master key**, ciphertext in DataStore. |
| 12 | "Data never leaves your phone" | So **`allowBackup=false`** and no cloud/device-transfer extraction. Consequence: a new phone or reinstall loses everything until the Phase 3 encrypted export exists. The API key is Keystore-bound and can never be restored from any backup, so it must be re-entered. |
| 13 | Latest stable SDK | compileSdk **37.2** (required by current Compose). **targetSdk is 36**, deliberately: I can't verify Android 17's background/FGS behaviour changes on a device from here, and targeting blind is how background work breaks quietly. Bump after testing on an Android 17 device. |
| 14 | Per-query pricing "from the official docs" | flightaware.com was **not reachable** from the build environment (and the request to allow it was declined), so the prices below are **unverified**, from memory. Every cost lives in one file (`AeroApiCosts.kt`); fix it there and the budget maths follows. |
| 15 | Multi-leg card with total trip countdown (Home) | Needs trips, which are Phase 2. The `trips` table and `flights.trip_id` exist now, so there's no migration later for that. |
| 16 | Missing from the brief | **AeroAPI Personal tier rate limit is 10 result sets/minute.** Fine for one person, but the app maps HTTP 429 and stops the cycle rather than hammering. |
| 17 | Missing from the brief | **OEM battery killers** (Samsung, Xiaomi, etc.) will defeat WorkManager regardless of code quality. Settings shows exact-alarm, notification and battery-optimisation status with fix buttons. |

## 2. Module structure

```
:app                      Application, single Activity, NavHost wiring, app-level DI (clock, dispatchers, scope)
:feature:flights          Home list + flight detail
:feature:addflight        Lookup → pick leg → booking, manual fallback
:feature:settings         API key, budget/spend, home airport, passport, alerts, system status
:tracking                 WorkManager worker, live foreground service, exact alarms, receivers, notifications
:core:data                Repositories, FlightRefresher (provider → merge → diff → persist), TrackingController port
:data:providers           FlightDataProvider interface + AeroAPI implementation (DTOs, normaliser, client, costs)
:core:network             Shared Ktor client + JSON config
:core:database            Room: user DB (WaypointDatabase) + reference DB (ReferenceDatabase asset)
:core:datastore           Settings (DataStore) + Tink-encrypted API key store
:core:ui                  Shared feature widgets (booking form, time display, error copy)
:core:designsystem        Tokens, theme, typography, core components
:core:domain   (JVM)      Pure logic: diff engine, polling planner, budget policy, ident parser, seat inference, quiet hours, status summary
:core:common   (JVM)      Time zones, countdowns, geo maths, Outcome/AppError, clock, qualifiers
:core:model    (JVM)      Plain data classes, no framework dependencies
build-logic               Convention plugins (android library/app/compose/feature, jvm, hilt, room)
tools/reference           Reference DB generator (airports + aircraft types)
```

Rules enforced by the dependency graph:
- Features never depend on each other, or on `:tracking` / `:data:providers`. They talk to `:core:data` only. `TrackingController` is an interface in `:core:data`, implemented in `:tracking`.
- Nothing outside `:data:providers` sees provider JSON. Provider "ports" (`ApiUsageRecorder`, `AirportDirectory`, `ApiKeyProvider`) are satisfied by adapters in `:core:data`, so storage never leaks into the provider and provider types never leak out to features.
- The core logic sits in pure-JVM modules, so its tests run in milliseconds with no Android.
- **Adding a provider** (Flightradar24 / AeroDataBox) = one class implementing `FlightDataProvider` plus a binding in `ProvidersModule`. Its costs go in its own cost table.

Toolchain: AGP 9.5.3 (built-in Kotlin), Kotlin 2.4.21, KSP 2.3.14, Gradle 9.9.3, Hilt 2.60.1,
Room 2.8.5, Compose BOM 2026.11.01, Ktor 3.6.2 (OkHttp engine), WorkManager 2.12, Tink 1.24.
minSdk 29: java.time is native, Android 10+ ships updatable tzdata, and it's ~97 % of active devices.

## 3. Schema

### User database `waypoint.db` (v1, exported to `core/database/schemas/`, never destructive)

| Table | Purpose / key columns |
|---|---|
| `trips` | `id`, `name`. Date range is **derived** from member items (flights now, hotels later), so it never goes stale. |
| `flights` | Marketing ident (`airline_iata`, `airline_icao`, `flight_number`), `operating_ident`, `codeshares`, `local_departure_date`, origin/destination (`iata`, `icao`, `name`, `city`, **IANA `time_zone`**), live state prefixed `live_*`: status, scheduled/estimated/actual dep+arr (**UTC epoch ms**), actual takeoff/landing, terminals, gates, baggage belt, aircraft type, registration, diverted_to, and `live_inbound_*` (inbound ident, provider id, origin, status, times). Also `provider_id`, `provider_flight_id`, the `baseline_*` (last-announced departure/arrival/inbound projected delay), `last_polled_at`, `catch_up_polled_at`, `is_manual_entry`, `trip_id` FK (SET NULL). |
| `bookings` | PK = `flight_id` (CASCADE). PNR, seat, cabin class, seat type + source (INFERRED/USER), check-in open time, notes, per-flight toggles (changes, inbound warnings, live notification). |
| `flight_snapshots` | Every poll's normalised state (same `live_*` shape) + labels/zones needed to phrase events. Index `(flight_id, polled_at)`. |
| `flight_events` | Type, old/new value, human message, `notified`. Index `(flight_id, occurred_at)`. |
| `api_call_logs` | Timestamp, provider, endpoint, result sets, estimated cost, HTTP status, success. Sum since month start = spend. |
| `profile` | Single row: home airport, home zone, passport **expiry date only**. |

Times are stored as UTC instants plus the airport's IANA zone and are only converted at display
time, so DST and next-day arrivals are always correct.

**Hotels (later):** a `hotels` table with `trip_id` FK, check-in/out as `LocalDate` + the hotel's zone.
Trips derive their range from flights ∪ hotels. That's v2 with one additive migration.

### Reference database `reference.db` (bundled asset, read-only, separate)
`airports` (5,335 rows: IATA, ICAO, name, city, country, lat/lon, IANA zone, size rank) and
`aircraft_types` (66 ICAO types, name, manufacturer, typical layout, widebody flag). 720 KiB.
It's a separate Room database so updating airports = regenerate the asset and bump its version.
Destructive re-copy is safe there and the user's DB is never touched. The generator builds tables
from Room's own exported DDL, and a Robolectric test opens the real asset through Room to prove it
validates.

## 4. AeroAPI usage, pricing and monthly cost

> ⚠️ **Prices unverified.** flightaware.com was unreachable from the build environment. These are
> FlightAware's published per-result-set fees as I remember them. Check
> https://www.flightaware.com/aeroapi/portal/resources and correct `AeroApiCosts.kt` if needed.

| Endpoint | Used for | Est. fee / result set |
|---|---|---|
| `GET /flights/{ident}?ident_type=designator&start&end` | Add-flight lookup within ±2 days; status when no `fa_flight_id` yet | **$0.005** |
| `GET /flights/{fa_flight_id}?ident_type=fa_flight_id` | Status polls (1 record) and the inbound aircraft | **$0.005** |
| `GET /schedules/{start}/{end}?airline&flight_number` | Lookup/polls more than 48 h out (timetable only) | **$0.005** |
| `GET /history/flights/{ident}` | Optional lookup when logging a past flight older than 10 days (asks first) | **$0.025** |

Personal tier: no monthly minimum, **US$5/month free**, 10 result sets/minute. Every request
sends `max_pages=1`, so a call costs exactly one result set. Failed calls are logged at $0.

### Per-flight call count (added 21 days out, the polling table as specified)

| Phase | Interval | Flight calls | Inbound calls |
|---|---|---|---|
| > 7 days (14 days) | 24 h | 14 (schedules) | — |
| 7 d → 24 h | 12 h | 12 | — |
| 24 h → 4 h | 60 min | 20 | 20 |
| 4 h → departure | 10 min | 24 | ~18 (stops once the inbound lands, typically ~1 h before departure) |
| Post-landing | catch-up + belt | 1 + ~3 | — |
| App opens / pull-to-refresh | > 5 min stale | ~10 | — |
| **Total** | | **~84** | **~38** |

≈ **122 calls ≈ $0.61 per flight**. (The planner's lifecycle simulation test asserts 70–90 flight polls and 30–45 inbound polls.)

### Monthly estimate (~6 flights, Perth ↔ Manila, some with a connection)
- 6 legs: 6 × $0.61 = **$3.66/month**. That's 73 % of the free $5.
- 8 legs (two connections): **$4.88/month**. That's 98 % of $5, so you'll hit the 80 % conservation mode late in the month (intervals double) and may brush 100 %.

Where the money goes: **~50 % is the 10-minute live window plus inbound tracking.** If you
regularly fly more than 6 legs a month, either set the budget to ~$8 or accept doubled intervals
in the last week. Cheap optimisations not yet done:
1. Skip > 7-day polling: −$0.07/flight.
2. On a same-aircraft connection, the second leg's inbound is your first leg: dedupe it (−~$0.09).
3. Poll the inbound every 20 min in the live window.

### Budget enforcement
`BudgetPolicy`: below 80 % normal; **≥ 80 % every interval ×2** (live 10 → 20 min); **≥ 100 % no
polling** except one post-landing catch-up per flight (and no belt polling after it). Pull-to-refresh
and app-open refreshes are blocked at 100 %. Add-flight lookups are user-initiated and always
allowed, and each one is logged and counted.

## 5. Background execution

| Window | Mechanism | Why |
|---|---|---|
| Daily / 12 h / hourly | One **unique WorkManager** one-off job at the earliest due poll across all flights, network-constrained, re-planned after every run | Survives reboot and Doze-friendly. One job no matter how many flights. Not a PeriodicWork, because the intervals are adaptive. |
| Start of the 4 h window | **Exact alarm** (`setExactAndAllowWhileIdle`) → receiver → start FGS | Android 12+ forbids starting a FGS from the background. Exact alarms are an explicit exemption. `USE_EXACT_ALARM` (33+, auto-granted) and `SCHEDULE_EXACT_ALARM` (31–32). Falls back to an inexact allow-while-idle alarm if the user revokes it. |
| Final 4 h | **Foreground service**, type **`specialUse`**, ongoing countdown notification. Ticks driven by exact allow-while-idle alarms (each tick holds a 60 s wakelock) | WorkManager can't go below 15 min, and `delay()` doesn't fire in Doze. `specialUse` because no predefined type fits. `dataSync` is capped at 6 h/24 h on Android 15 and slated for deprecation. Self-cap 8 h. It stops at actual departure or expected departure + 30 min, then hands back to WorkManager. |
| Live service can't start (OEM/user blocked) | WorkManager covers live flights every 15 min | Degrades, never stops. |
| Post-landing | Network-constrained catch-up job at expected arrival (runs when connectivity returns), then every 5 min ≤ 30 min if no belt. Retries every 15 min if landing isn't confirmed yet, gives up 6 h after expected arrival | Matches "catch-up when connectivity returns". The give-up rule prevents infinite catch-ups when data never says "landed". |
| App open / pull-to-refresh | Direct refresh if the last poll is > 5 min old (pull: > 60 s) | Debounced so repeated pulls don't burn money. |
| Reboot / time or zone change / exact-alarm permission change | Receiver → re-plan | Alarms don't survive reboot. Zone changes move every countdown. |

Failure handling: provider calls never throw (`Outcome`). Offline doesn't mark the flight as polled,
so the next chance retries. Errors that would hit every flight (offline, no key, 401, 429) stop the
cycle early. The worker always returns `success` because retry timing is the planner's job, not
WorkManager's exponential backoff, which would ignore the budget. A single mutex serialises refreshes
so a manual pull and a background poll can't double-report a change.

Per-flight "live notification" off → that flight is polled by WorkManager at 15 min instead. A FGS
can't run without a visible notification.

## 6. Notifications
15 channels, one per event type, grouped into "Flight changes" and "Your aircraft". Importance is high
for cancellation/diversion/gate change/inbound warning and low for departed/inbound movements.
Quiet hours use the **device's** zone (where you are, not home) and post silently, except
cancellations and gate changes within 4 h of departure. Taps deep-link to the flight detail.

## 7. Phase 1 summary

### Works (compiles, unit-tested where logic matters)
- Full module scaffold with convention plugins. `assembleDebug` builds.
- Room user schema v1 (exported) and a migration scaffold. Bundled reference DB (5,335 airports with offline-resolved IANA zones, 66 aircraft types), with the asset proven to pass Room validation.
- Settings: Tink/Keystore-encrypted API key, budget, delay threshold, turnaround, quiet hours, 24 h clock, home airport (sets home zone), passport expiry. Background-permission status panel.
- AeroAPI provider: lookup (live vs schedules by horizon, local-date filtering, multi-leg, codeshares), status by `fa_flight_id` with fallback, inbound lookup, error mapping, cost logging.
- Add flight: number + date → lookup → pick leg → booking (PNR, seat, cabin, seat type, notes). Manual entry with offline airport search.
- Home: cards with live countdown, status pill, gate/seat/ref, inbound hint, pull-to-refresh, no-key and budget banners.
- Detail: departure/arrival in airport time with home time underneath, time difference, terminal/gate/belt, "Where's my plane", aircraft + registration, booking ref/seat tap-to-copy (offline), notes, event timeline, edit booking, delete.
- Diff engine (all 15 event types, baseline creep handling, inbound early warning), adaptive polling planner, budget policy, live FGS, exact alarms, WorkManager, boot/time receivers, per-type notification channels, quiet hours.
- **137 unit tests, 0 failures**: diffing (48), polling schedule (27 incl. full-lifecycle simulation), time zones/countdown/geo, normalisation against JSON fixtures, provider endpoint selection/errors via Ktor MockEngine, merge logic, Room (Robolectric).

### Stubbed / not verified
- **No on-device run.** The build container has no KVM, so no emulator. FGS start-from-alarm, Doze behaviour, notification rendering and the actual UI have **not been exercised on a device**. That's the first thing to do.
- **AeroAPI fixtures are synthetic**, built to the documented schema because no key was available. Field names follow the v4 docs. Re-record real responses with your key and drop them in `data/providers/src/test/resources/aeroapi/`.
- **Pricing unverified** (see §4).
- `BOARDING` never fires with AeroAPI (see §1.2).

### Known gaps
- No Compose UI tests, previews or screenshot tests yet.
- No migration tests yet (only v1 exists). Add `MigrationTestHelper` tests with v2.
- Release build is untested (R8 rules are a reasonable starting point and unverified).
- `:app:lintDebug` is clean except `OldTargetApi` (deliberate, see §1.13).

### Next steps
1. Install on a real phone, add your key, track one real flight end to end, and watch the live window and catch-up.
2. Verify AeroAPI prices, then replace the synthetic fixtures with recorded ones.
3. Phase 2: boarding-pass scan (BCBP parser), check-in/leave-for-airport/passport reminders, trips + layovers, seat view, share, calendar, widget.

## 8. Phases 2 & 3 summary

### Added
| Feature | Where | Notes |
|---|---|---|
| **Past flights / logbook** | `:feature:addflight`, `:feature:flights/logbook` | Pick a past date → logbook mode. Within 10 days: normal $0.005 lookup. Older: paid history lookup behind a confirm dialog, or free manual entry (flight number, times, aircraft and registration all optional). "Save & add another" chains legs. History is `is_historical` and never polled. |
| Schema v2, v3 | `:core:database` | Room AutoMigrations: v2 = nullable flight number + `is_historical`; v3 = per-booking airport buffer/drive time. Migration tests cover 1→2, 2→3, 1→3 with data. |
| **Stats** | `:core:domain/stats`, `:feature:stats` | Everything in the brief's list. Duration precedence: wheels-off→on, gate actuals, schedule, then distance estimate (flagged). On-time = arrival ≤ 15 min (DOT/OAG). Airline = operating carrier when known. |
| **Route map** | `:feature:stats` | Natural Earth 1:110m land (public domain, 20 KiB asset, generator in `tools/reference/build_world_map.py`), equirectangular, great-circle arcs split at the antimeridian, auto-fit, pinch/pan. No map SDK, no key, fully offline. |
| **Yearly recap** | `:feature:stats` | Swipeable story + summary card rendered via a Compose GraphicsLayer and shared as a PNG through a FileProvider. |
| **Boarding pass scan** | `:core:bcbp`, `:feature:scan` | Pure-Kotlin IATA Resolution 792 parser (multi-leg, conditional/repeated sections, issue-date-based year resolution). CameraX + ML Kit **bundled** model (offline) for PDF417/Aztec/QR, plus gallery screenshots. Pre-fills add-flight and runs the lookup. Passenger name is parsed but never stored. |
| **Reminders** | `:core:domain/reminders`, `:tracking/reminders` | Check-in (24 h default; EK/SQ/CX/QR 48 h; booking override), leave for airport (expected departure − buffer − drive, so it moves with delays), boarding soon (−45 min: time-based because AeroAPI has no boarding status), passport (< 6 months, international only, once per flight). The receiver re-plans from fresh data before posting. Reminders ignore quiet hours on purpose. |
| **Trips & connections** | `:core:domain/trips`, detail + home | Connections are *inferred* (next leg departs where this one lands within 24 h), so warnings work without trips. Tight < 60 min; a notification fires once when a poll pushes a connection below that. Trips are created/assigned from flight detail. |
| **Share / calendar** | detail screen | Share text in airport-local time with city names. Calendar via `ACTION_INSERT` (the user's calendar app; no account of ours). |
| **Seat view** | detail screen | Generic cabin slice around your row from the aircraft's typical layout, clearly labelled generic, plus a link to aeroLOPA. |
| **Widget** | `:feature:widget` | Glance "Next flight". Refreshed after every re-plan via a `FlightSurfaces` port so tracking doesn't depend on the widget, plus the 30 min platform floor. |
| **Encrypted backup** | `:core:data/backup`, Settings | PBKDF2-HMAC-SHA256 (210k iterations) → AES-256-GCM over gzipped JSON with an authenticated header. Saved wherever you choose (SAF). Restore **merges** and skips duplicates, never deletes. Excludes API keys (Keystore-bound), call logs and raw snapshots. |

### Honest gaps (Phases 2–3)
- **The history endpoint's price is unverified**, like the rest (§4), and I'm not certain the Personal tier includes `/history`. If it returns 401/403 the app says so; manual entry is the fallback.
- **Check-in and aeroLOPA links go to a web search**, not hard-coded airline URLs. Hard-coded links rot and I couldn't verify them. One extra tap, but never a dead link.
- **The 48 h check-in table is four airlines** I'm confident about. Everyone else uses your default.
- ~~No dedicated Trips list screen.~~ Done in §13.
- **No CSV import** of history from other apps (myFlightradar24/Flighty exports). It's the obvious next step for bulk backfill; I didn't guess at their formats.
- **The widget countdown is coarse.** Glance can't run a live chronometer, so it shows the departure clock time plus "in 2h 14m" as of the last refresh.
- **The recap image is captured from the on-screen card**, so it follows the phone's screen width.
- **Still no on-device verification** of the camera scanner, widget, FGS or alarms from this environment. The CI-built APKs are the test vehicle.

## 9. Round 4 additions
| Feature | Notes |
|---|---|
| **Flight route map + offline position estimate** | Shared `FlightMap` (`:core:ui/map`). `PositionEstimator` (tested): takeoff = reported wheels-off else gate-out + 15 min; landing = reported touchdown else expected gate-in − 8 min; linear in time along the great circle. "Near <airport>" from the bundled DB. **It's a guess:** real tracks follow airways and winds, so expect errors of a few hundred km mid-flight. |
| **Weather** | `:data:weather` behind a `WeatherProvider` interface. Open-Meteo hourly forecast at the expected departure/arrival hour (≤ 15 days out), cached 1 h per airport/hour. Sends airport coordinates only. Toggle in Settings. Open-Meteo is free for non-commercial use. |
| **Time differences** | Destination vs origin on the detail header, plus each airport vs home (already present). |
| **Terminal + airline badge on cards** | Offline monogram always; optional real logo from Google Flights' public CDN (`gstatic.com/flights/airline_logos`). **That endpoint is unofficial** and can change; failure falls back silently. Toggle in Settings. |
| **Multi-stop flights** | Legs of one flight number that chain (`LegChains`, tested) can be added together as a trip. Multi-leg boarding passes: "add all" looks up each leg with its own seat/PNR/cabin; legs it can't find are reported, not guessed. |
| **Distance for a date range** | Already in Stats (Custom chip). |

## 10. Round 5: satellite map, late-arrival flag, compact cards
- **Satellite map, offline:** NASA Blue Marble shaded relief + bathymetry (public domain) from NASA GIBS, EPSG:4326 level 3 stitched to one 5120×2560 JPEG (1.6 MB, `tools/reference/build_satellite.py`). It's equirectangular, so it lines up exactly with the existing projection. Only the visible region is decoded (`BitmapRegionDecoder`, RGB_565, sub-sampled), so memory stays small. ~7.8 km/px, sharp to ~2× zoom, soft beyond. A street-level zoomable satellite map would need online tiles (Esri/Mapbox terms, keys): not done, on purpose.
- **Place names:** route endpoints (bold) plus major-airport cities around the route from the bundled DB; priority-based collision culling, constant size while zooming, kept clear of the plane icon.
- **"Lands late" flag:** new `StatusTone.ARRIVING_LATE` (its own colour) and `FlightEventType.ARRIVAL_DELAY` when the departure is on time but the arrival estimate slips ≥ threshold. **Bug fixed:** when AeroAPI had only a runway (`estimated_off`) estimate, it was compared with the gate (`scheduled_out`) schedule, so normal taxi time looked like a ~15 min delay. Runway estimates are now shifted by the scheduled taxi time, and AeroAPI's free-text "Delayed" is ignored when times exist.
- **Compact cards:** airline name (OpenFlights airlines, ODbL, bundled; reference DB v2), both endpoints with time (+1 day marker), code, city and airport name, duration, a one-line countdown and terminal/gate/seat. Logos sit on the dark surface colour.
- **Credits** screen in Settings (Open-Meteo CC BY 4.0 and OpenFlights ODbL require attribution).

## 11. Opt-in Google backup (supersedes §1.12 "allowBackup=false")
- **Off by default.** `WaypointBackupAgent` (fullBackupOnly) backs up nothing unless the user turns on Settings → Backup → "Back up to Google". The flag is in plain SharedPreferences because the agent runs in Android's restricted backup mode (no Application, no Hilt).
- **End-to-end encrypted only:** `data_extraction_rules.xml` uses `disableIfNoEncryptionCapabilities="true"` (Android 12+); `backup_rules.xml` uses `requireFlags="clientSideEncryption"` (Android 9–11). Encryption is keyed to the screen lock, so Google stores data it can't read, and without a screen lock nothing is uploaded.
- **Included:** `waypoint.db` (+ WAL/SHM after a `wal_checkpoint(TRUNCATE)`), `datastore/settings.preferences_pb`, the opt-in flag. **Excluded:** API key ciphertext + Tink keyset (Keystore-bound, so the key must be re-entered on a new phone), `reference.db` (re-copied from the APK), caches. Device-to-device transfer during phone setup uses the same include list.
- **Behaviour:** Android runs it about once a day when idle, charging and on Wi-Fi (25 MB quota). Restore happens during new-phone setup ("restore from Google"); Room migrations upgrade an older restored schema. Alarms and WorkManager jobs are re-planned on first app open.
- **Not verified on a device:** backup and restore can only be exercised on a real phone (`adb shell bmgr backupnow dev.waypoint.debug` to force one).

## 12. In-flight accuracy for delayed departures + sharp map
**Bug:** the live window ended 30 min after expected departure. When FlightAware never updated a delayed estimate, the app assumed the plane had left and started the position estimate while it was still at the gate.
- **Polling holds on the ground:** while not departed, polling continues until expected departure + 3 h (every 15 min after expected + 30 min). Departure = reported, or the user's manual takeoff.
- **Estimator never runs against fresh on-ground data:** a report < 25 min old saying "not departed" shows AT_GATE/HOLDING instead of a moving plane. Once data goes stale (phone in flight mode), takeoff is assumed no earlier than last-seen-on-ground + 5 min.
- **"I've taken off" button** (detail screen, schema v4 `manual_takeoff_at`, undoable). Overrides everything except a reported wheels-off; landing = takeoff + planned block time. Home card and widget use it too.
- **GPS (optional, permission asked on the toggle):** GPS works in flight mode. A fix < 3 min old is authoritative; ground speed ≥ 70 m/s auto-sets takeoff; ETA from ground speed. Shows altitude/speed. Window seat recommended; fixes are only used while the detail screen is open (no background location).
- **Sharp map:** NASA GIBS Blue Marble tiles (levels 4–7, ~0.5 km/px at max) loaded for the visible area over the bundled base. The route corridor is prefetched when the flight is opened (levels 4–7 on unmetered, 4–5 on metered), so it stays sharp offline in the air. Disk cache in `filesDir/gibs`, LRU-trimmed at 200 MB. Sends only tile coordinates to NASA.
- **Limits:** Blue Marble is 500 m imagery, not street-level. GPS in a cabin is unreliable away from windows. Not verified on a device.

## 13. Trips screen (`:feature:trips`)
- **Domain:** `TripSummaries` (`:core:domain/trips`, tested): dates and day count derived from legs, route with connections collapsed, distance/airborne via the stats engine, countries, phase (upcoming / in progress / done), next leg, and the gap between each pair of legs: **connection** (same airport, < 24 h; tight/missed colouring reuses `Connections`), **stay** (nights in the city) or **overland** (next leg leaves a different airport, e.g. NRT → HND). Cancelled legs are shown but not counted. `suggestName` gives "Tokyo" for a round trip, "Cebu → Tokyo" otherwise.
- **Data:** `TripRepository` adds `observeOverviews()` (summaries joined with bundled airport data, current trips first then past), `create(name, flightIds)`, `addFlights`, `delete` (flights stay, ungrouped), all in Room transactions. Trips are still never stored empty.
- **UI:** list (Upcoming / Past cards with dates, route, flights · distance · time in the air) → detail (summary tiles, map of all legs with the next leg highlighted, itinerary with layovers/stays between legs, per-leg menu to open or remove, add flights, rename, delete). New trips are made by ticking flights in a bottom sheet; flights already in another trip are flagged "Moves from …". Entry points: suitcase icon on Home; the trip card on a flight's detail opens its trip.
- No schema change. Hotels can join later via a table referencing the trip id.

## 14. Stays: hotels, Airbnb, hostels, friends (schema v5)
- **Model/DB:** `Stay` (kind, name, address, check-in/out dates with optional times, the place's time zone, confirmation, phone, link, notes). New `stays` table, FK to trips with cascade delete; `AutoMigration(4 → 5)` covered by `MigrationTest` (data kept, cascade verified). A stay always belongs to a trip; trips can now start with no flights.
- **Trip roll-up:** `TripSummaries` folds stays into dates, phase (a trip stays "in progress" until the last check-out), stay count and nights booked; each gap between flights lists the stays that cover it. `TripTimeline` orders flights, ground time and stays (a stay never sorts before the flight that lands on its check-in day). "N nights in Tokyo" is hidden when a stay already explains it. `StaySuggestions` pre-fills the form with the first uncovered nights and that city's time zone. All tested.
- **UI:** "Add stay" on the trip; form with type chips, address, city/time-zone picker, dates (moving check-in keeps the length), optional times, confirmation, phone, link, notes. Stay rows show dates, nights, times, confirmation and address; menu: Open in Maps (`geo:` intent with the address), Call, Open booking, Copy confirmation, Edit. "Tonight: …" on the trip card and list.
- **Backup:** encrypted backup format 2 adds stays (older files still restore; stays de-duplicated on re-import). Google backup carries them inside the DB.
- **Not done:** no booking import (Airbnb/Booking.com have no personal API; email parsing would need inbox access), no geocoding (stays aren't on the map; the address opens your maps app instead), check-in/out reminders added in §15.

## 15. Stay reminders + notification manager
- **One switchboard:** `NotificationKind` (`:core:model`) lists every notification Waypoint can post (24, in 5 groups), with `NotificationSettings` (the set switched off) in `AppSettings`. Every poster checks it: `EventNotifier` (all flight events + tight connections), `ReminderPlanner` (check-in, leave, boarding), passport check, `StayReminderPlanner`, and `PollCycle` (live countdown). New notifications must be added to the enum, nowhere else.
- **Migration:** stored as a string set of disabled kinds; the four old reminder switches are read once and folded in (tested in `NotificationPrefsCodecTest`), then dropped on the first write. Nothing is reset.
- **Settings → Notifications:** grouped switches with descriptions, "All on/off" per group, an "Android is blocking notifications" card with a fix button, and a link to Android's per-channel sound settings. Changes re-plan immediately (alarms cancelled/created). The Reminders card is now "Reminder timing" only. Per-flight booking switches still apply on top.
- **Live countdown caveat:** the countdown is the foreground service that also polls every few minutes in the final hours; switching it off falls back to WorkManager (slower updates near departure). Said in its description.
- **Stay reminders:** check-in at the booked time (falls back to ~15:00 and says "usually"), check-out one hour before the booked deadline (a reminder at the deadline is too late to act on). In the stay's own time zone, with confirmation and address; tapping opens the trip (new trip deep link). Exact alarms carry ids only; the receiver re-plans before posting, so edited/deleted/switched-off stays never ring stale. Saving or deleting a stay re-plans. Reminders ignore quiet hours (you booked the time), like flight reminders.

## 16. Trip organiser: documents, plans, packing (schema v6)
Goal: one app for the whole trip (Flighty + Tripsy, local-only).
- **Schema v6** (`AutoMigration 5 → 6`, tested incl. cascades): `plans`, `documents`, `checklist_items`. Documents FK-cascade from their trip, flight, stay or plan. A flight's document has no trip id, so it survives the trip being deleted or the flight moving. Empty-trip cleanup counts plans, documents and lists too.
- **Plans** (`Plan`, `PlanKind`): car hire, train, bus, ferry, transfer, tour, restaurant, event, other. Local date/time in the place's zone, optional end, from/to for transport, confirmation, phone, link, notes. Folded into trip dates, phase and the itinerary timeline (`TripTimeline.Booking`), tested.
- **Documents** (`TravelDocument`): 10 kinds (booking, boarding pass, ticket, receipt, insurance, visa, ID copy, health, itinerary, other), each with an optional file and reference / phone / expiry / notes. Files are copied (not linked) into app-private `files/documents` by `DocumentFiles` (50 MB cap per file; camera photos via `TakePicture`, with the CAMERA permission the scanner already declares). They open and share through a non-exported `DocumentFileProvider` with one-off URI grants. Unreferenced files are swept after cascade deletes (6 h grace for half-filled forms).
- **Where documents live:** the trip's Documents tab (grouped by kind, labelled with their flight/stay/plan, flagged red if they expire before the trip ends) and a Documents card on every flight. A travel insurance document with a phone number becomes a one-tap "call insurer" card on the itinerary.
- **Packing / to-do list:** per trip, sections, progress, add your own, "untick all" for the trip home, and 6 templates (Essentials, Beach, Cold, Business, Long-haul, Before you go) applied additively without duplicates.
- **Trip screen** is now tabbed: Itinerary / Documents (n) / Packing x/y. Shared form fields (`FormFields.kt`) serve the stay, plan and document editors.
- **Backup:** encrypted export format 3 carries plans, lists and document *details*. **Document files are not in the export or Google backup** (size; Google's 25 MB quota would stop all backups). They do move with a phone-to-phone transfer (`device-transfer` includes `files/documents`). A restored document without its file says so in its notes.
- **Not done yet:** expenses/budget, opening hours and maps for plans (no geocoding offline), sharing a trip with someone, reading bookings from email (needs inbox access, against the local-only rule).

## 17. Share to Waypoint (Claude booking import)
- **Flow:** share an email (text), PDF or screenshot to Waypoint from any app (or Trips → ✨ → pick a file / paste text) → Claude reads it → review screen (every item ticked, untick what you don't want; new trip or an existing one, with the trip whose dates overlap pre-selected) → saved into the trip, with the original file attached as a document.
- **Model:** Claude Opus 5.5 (`claude-opus-5-5`), effort `medium` set explicitly, structured outputs (JSON schema in `ItinerarySchema`; every object closed and fully required, tested), server-side refusal fallback (`fallbacks: "default"`, beta `server-side-fallback-2026-07-01`). Chosen for accuracy on messy, multi-leg confirmations; an import costs roughly 2–6¢ and imports are rare. The system prompt is fixed (cacheable); today's date goes in the user message so year-less dates resolve forward.
- **Modules:** `:data:ai` (official `com.anthropic:anthropic-java` 3.17.0; `BookingExtractor` interface + `ClaudeBookingExtractor`; `ImagePrep` downsizes photos to 1600 px). `:core:data/importer` (`ImportMapper`: Claude's strings → checked models; airport codes must exist in the bundled DB, unparseable items are listed as "left out", zones come from the stated zone, else the landing city, else the last arrival; overnight arrivals roll to the next day; tested. `ImportRepository`: read → draft → apply). `:feature:importer` (review screen). Share intent filters in `:app` (`SEND` text/html/pdf/images, `SEND_MULTIPLE` pdf/images).
- **Saving goes through existing paths:** flights use FlightAware lookup when a key is set and the date is in range (so they track live), else the confirmation's times (manual entry) or the logbook (past); the usual duplicate merge applies, and an existing flight already in another trip is left there and reported. Stays/plans/documents use the trip content repositories. A single-booking confirmation is attached to that stay/plan; anything broader to the trip.
- **Privacy:** opt-in. The Claude key is stored like the FlightAware key (Keystore-encrypted). Only what you share is sent, directly to Anthropic with your key; nothing in the background. The prompt tells Claude never to return passport/card numbers/DOB and to treat document text as data, not instructions.
- **Tested here:** schema rules, reply parsing, mapper rules, and the SDK's real request/response cycle against a local fake API (model, schema, fallbacks, effort, content order, beta header, auth, refusal, 401). **Not tested:** a live call to Claude (no key in this environment) and on-device behaviour.
- **Known cost:** the SDK's core jar is ~51 MB (every API type); the unminified debug APK grew ~127 → ~183 MB. The SDK ships R8 rules; enabling minification on the CI build is the fix (not done yet: needs on-device verification of Hilt/Room/serialization keep rules).

### 17a. Fix: every import failed with HTTP 400
- **Cause:** the schema had 32 nullable (`anyOf [..., null]`) fields; structured outputs allow at most **16 union-type fields** (and 24 optional fields) per request, and reject anything over with a 400 ("Schema is too complex for compilation"). The schema tests checked closed objects and required keys but not this limit.
- **Fix:** "not stated" is now an empty string (plain `string`), the optional document is a 0–1 item `documents` array, and cabin uses `UNKNOWN`. Zero union types. `ItinerarySchemaTest` now enforces the documented limits; `ImportMapper` treats blank as absent (tested).
- Errors now show the API's own message (`apiMessage()`), not just the status code.
- Images Claude doesn't accept (e.g. HEIC) are re-encoded to JPEG, and never sent mislabelled.

## 18. Removed: documents, plans and packing lists (schema v7)
Removed at the user's request (they won't use them). Supersedes §16 and the document/plan parts of §17.
- **Database:** `AutoMigration(6 → 7, spec = UserMigrations.DropTripContent)` drops `documents`, `plans` and `checklist_items` (tested: trips, flights and stays survive, the three tables are gone). Any data in them is deleted on update.
- **Files:** `LegacyFiles.clean` deletes `files/documents` on app start (a no-op once gone). FileProvider, camera feature flag and the device-transfer rule for documents are removed.
- **Trip screen:** back to one itinerary (flights, ground time, stays); no tabs, no insurance shortcut. Trip summary/timeline no longer know about plans.
- **Flight screen:** Documents card removed.
- **Share to Waypoint:** now flights and stays only. Claude's schema has just those (3 objects, still zero union types); shared files are read into memory for the request and never stored; nothing is attached to the trip.
- **Backup:** export no longer has plans/documents/checklists; older format-3 files still restore (unknown keys are ignored), those parts are skipped.

## 19. Fix: AeroAPI overspend ($16.64 in 9 days)
From the user's AeroAPI usage page (Dec 1–9): `/flights/{ident}` 653 calls = $3.26; `/schedules` 669 calls = **$13.38**.
- **Wrong price:** schedules cost **$0.02** per call, not the assumed $0.005 (marked UNVERIFIED). The budget guard therefore saw ~¼ of the real spend and never throttled. Fixed in `AeroApiCosts` (now checked against the bill).
- **App-open refresh:** every foregrounding re-polled every tracked flight older than 5 min, including far-future ones on the 4× schedule lookup: ~75 schedule calls a day. Now opening the app only refreshes flights within 48 h (live status); schedule-data flights wait for their own slot (tested).
- **Far-out cadence:** > 7 days out weekly (was daily); 7 days → 24 h daily (was 12-hourly). One flight's full lifecycle ≈ 60 calls (was ≈ 80), almost all of them the cheap live lookup in the final day.

## 20. Home vs History
- **Home** shows upcoming flights (including in the air and held at the gate) plus a **Landed** section for 24 h after arrival (cancelled: 24 h after the scheduled departure). Older flights live only in History; home shows "N past flights in History ›". Rule in `HomeSections` (`:core:domain/home`, tested: landed/stale/cancelled/no-times cases). A tracked flight with no landing report counts as arrived once its expected arrival has passed.
- **History** (was "Logbook") rows are denser than home cards: a date block, route and cities, local times (+1 for next-day arrivals), aircraft and seat, airline (operating carrier) and punctuality (early / on time ≤ 15 min / N min late / cancelled / diverted), with flight number, flight time and distance on the right. Year headers show flight count and distance. Values are computed once in `LogbookViewModel` (`LogEntry`).

## 21. Virtual passport
- **Where:** History → globe icon → Passport.
- **Rule** (`PassportStamps`, `:core:domain/passport`, tested): a stamp for every completed flight that lands in a different country than it left from (domestic flights add nothing; returning home stamps home, as at a real border). Entry date = local arrival date. Cancelled and diverted flights, and airports missing from the bundled DB, don't stamp. Filter by year; stamps in travel order. Country names from the platform locale (code as fallback).
- **UI** (`feature/flights/passport`): a cover with country and stamp counts for the chosen range, then paper pages of 4 stamps (2 × 2) in a `HorizontalPager` with dots. Each country has a stable ink colour and shape (double circle, rectangle, oval, octagon); each entry a small stable tilt and offset so pages look hand-stamped. Changing the year returns to the cover.

# Waypoint

A personal, local-only Android flight tracker. It stores your flights, tracks every change in the
run-up to departure (including the aircraft flying in to operate your flight), and notifies you
locally. No backend, no account. Data never leaves the phone except as direct calls to FlightAware
made with your own API key.

Features: live tracking with inbound-aircraft early warnings, boarding-pass scanning, reminders,
trips and connection warnings, a home-screen widget, a logbook of past flights, nerdy stats with an
offline route map and yearly recap, and encrypted backups.

Design decisions, the AeroAPI cost model and the honest list of gaps are in **[PLAN.md](PLAN.md)**.

## Install on your phone (no computer needed)
Every push runs **GitHub Actions → Android build**: unit tests, then a debug APK.
1. On your phone, open the repo on GitHub → **Releases** → newest `Waypoint 0.1.N (debug)`.
2. Download `waypoint-0.1.N-debug.apk` and open it. Allow "Install unknown apps" for your browser the first time.
3. New builds install over the old one and keep your data, because every build is signed with the same
   committed debug key (`app/waypoint-debug.keystore`).

The APK is also attached to each workflow run as an artifact (zipped). You can trigger a build by hand
from **Actions → Android build → Run workflow**.

## Requirements
- JDK 21 (the build uses a Gradle toolchain at 21; bytecode targets 17)
- Android SDK with **platform `android-37.2`** and build-tools 36+ (`sdkmanager "platforms;android-37.2" "build-tools;36.0.0"`)
- A device or emulator on Android 10 (API 29) or newer

Point the build at your SDK with `ANDROID_HOME` or a `local.properties` file:
```
sdk.dir=/path/to/Android/sdk
```

## Build and install the debug APK
```bash
./gradlew :app:assembleDebug
adb install -r app/build/outputs/apk/debug/app-debug.apk
```
Or in one step with a device attached: `./gradlew :app:installDebug`.
The debug build installs as `dev.waypoint.debug` alongside any release build.

On first launch, allow notifications. Then open **Settings → Background tracking** and make sure
exact alarms are allowed. Some phones (Samsung, Xiaomi, OnePlus) also need battery optimisation
set to "Unrestricted" for reliable background polling.

## Get an AeroAPI key
1. Sign in at https://www.flightaware.com/aeroapi/portal/ and choose the **Personal** tier
   (no monthly minimum, US$5 of usage free each month).
2. Create an API key in the portal.
3. In Waypoint: **Settings → FlightAware AeroAPI**, paste the key and tap **Save key**. It's encrypted
   with a hardware-backed Android Keystore key and never leaves the device.
4. Set a **monthly budget** under *API spend this month* (default $5). At 80 % Waypoint doubles
   its polling intervals. At 100 % it stops polling except one post-landing catch-up per flight.

Each flight costs roughly **US$0.60** to track end to end (about 120 calls). See PLAN.md §4 for the
breakdown, and check the current per-query fees in the FlightAware portal against
`data/providers/src/main/kotlin/dev/waypoint/data/providers/aeroapi/AeroApiCosts.kt`.

## Run the tests
```bash
./gradlew testDebugUnitTest :core:model:test :core:common:test :core:domain:test :core:bcbp:test
```
Pure logic (diff engine, polling planner, budget, time zones, parsing) lives in JVM modules and runs
in seconds:
```bash
./gradlew :core:domain:test :core:common:test
```
AeroAPI normalisation tests use JSON fixtures in `data/providers/src/test/resources/aeroapi/` and
never call the live API. The Room tests (`:core:database`) use Robolectric, which downloads an
Android runtime jar from Maven Central on first run.

## Regenerate the bundled airport database
```bash
python3 -m venv tools/reference/.venv
tools/reference/.venv/bin/pip install timezonefinder
./gradlew :core:database:kspDebugKotlin      # exports the Room schema the script reads
tools/reference/.venv/bin/python tools/reference/build_reference_db.py
```
Then bump `ReferenceDatabase.VERSION` so installed apps re-copy the asset.

## Project layout
```
app/                  Application, activity, navigation
feature/{flights,addflight,settings}
tracking/             Background polling, live foreground service, notifications
core/{model,common,domain}   Pure Kotlin
core/{database,datastore,network,data,ui,designsystem}
data/providers/       FlightAware AeroAPI (swap/add providers here)
build-logic/          Gradle convention plugins
tools/reference/      Airport + aircraft reference data generator
```

# Location Tracker

A simple Android app that tracks the device's location in the background using a
Foreground Service, stores every fetch in a Room database, and lets the user
change how often it fetches from a Settings screen.

Built in plain Java + XML, with no Kotlin/Compose, to match the assessment requirements.

## What it does

- **Foreground Service** (`LocationForegroundService`) keeps requesting location
  updates at a configurable interval and keeps running even if the app is
  minimized or swiped away from recent apps.
- Default fetch interval is **5 minutes**, changeable from the **Settings**
  screen at any time — including while the service is already running (it
  listens for the preference change and restarts the location request with
  the new interval, no app restart needed).
- Every successful fetch:
  - Shows a **Toast** with the coordinates and time.
  - Updates the ongoing **notification** (required to keep a foreground
    service alive).
  - Is **inserted into Room** (`location_records` table: id, latitude,
    longitude, timestamp).
- The main screen shows a live list of everything stored in Room (newest
  first), via a `LiveData` query — no manual refresh needed.

## Project structure

```
app/src/main/java/com/sudiptaroy/locationtracker/
├── MainActivity.java            # permission flow, start/stop service, RecyclerView list
├── SettingsActivity.java        # change fetch interval
├── LocationForegroundService.java  # the actual background tracking logic
├── adapter/LocationAdapter.java
├── db/
│   ├── LocationEntity.java
│   ├── LocationDao.java
│   └── AppDatabase.java
└── util/PrefsHelper.java        # SharedPreferences wrapper for the interval
```

## Running it

1. Open the project root in Android Studio (Iguana or newer recommended).
2. Let it sync. If Android Studio asks to generate a Gradle wrapper (the
   `gradle/wrapper` folder isn't checked in), accept it — or run
   `gradle wrapper --gradle-version 8.7` once from a terminal if you have
   Gradle installed locally.
3. Run on a **physical device** (background location behaves differently —
   and often more aggressively — on emulators, and the interview asks for a
   physical device anyway).
4. On first launch, tap **Start**. You'll be asked for:
   - Fine + coarse location
   - Background location (Android 10+, separate dialog by design)
   - Notification permission (Android 13+, for the ongoing notification)
5. Tap **Settings** to change the interval (in minutes) at any time.
6. Tap **Stop** to stop the service.

## Testing without waiting 5 real minutes

- In Settings, set the interval to `1` so you don't have to wait long between
  fetches.
- On an emulator, use the Extended Controls → Location tab (or
  `adb emu geo fix <lon> <lat>`) to simulate movement.
- On a physical device, just walking around or driving will naturally
  produce slightly different coordinates each fetch.
- To inspect the Room data directly: Android Studio → **View → Tool Windows
  → App Inspection → Database Inspector** while the app is running, then
  look at the `location_records` table.

## Notes on permissions / Android version behavior

- `ACCESS_BACKGROUND_LOCATION` must be requested **after** foreground location
  is already granted — the system enforces this as a separate step on Android
  10+, which is why the permission flow is split into two launchers in
  `MainActivity`.
- On Android 14 (API 34) a foreground service that uses location must declare
  `android:foregroundServiceType="location"` in the manifest and hold the
  `FOREGROUND_SERVICE_LOCATION` permission — both are already set up.
- If the user denies background location, the service will still run and
  fetch updates while the app is in the foreground, but Android may pause
  updates once the app is fully backgrounded for a while — this is expected
  OS behavior, not a bug in the implementation.

## What's intentionally simple here

This was built to clearly demonstrate the four required pieces (foreground
service, configurable interval, Toast feedback, Room storage) without extra
architectural layers (no MVVM/Hilt/Repository abstraction) — happy to walk
through how I'd extend it (WorkManager fallback for stricter battery
optimization, a Repository layer, unit tests for the DAO, etc.) in the
interview.

## APK

A debug APK isn't included in this repo since this sandbox doesn't have the
Android SDK / Google's Maven repo available to build one. To generate it
locally: **Build → Build Bundle(s) / APK(s) → Build APK(s)** in Android
Studio, output lands in `app/build/outputs/apk/debug/`.

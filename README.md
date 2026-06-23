Let me write a complete README that reflects the app as it stands now — including the redesigned UI, which the current one doesn't mention yet.Committed to the repo. Here's the README content — copy this straight into `README.md`:

```markdown
# Location Tracker

An Android app that tracks the device's location in the background using a
Foreground Service, stores every fetch in a Room database, and lets the user
change how often it fetches from a Settings screen — built in plain Java + XML
to satisfy the ATI Limited practical assessment requirements.

## Assessment requirements covered

| Requirement | Implementation |
|---|---|
| Service survives app minimize / removal from recents | `LocationForegroundService` + `START_STICKY` + persistent notification |
| Auto-fetch location at a configurable interval, default 5 min | `PrefsHelper` (default 5) feeds a `LocationRequest` |
| Settings screen to change frequency dynamically | `SettingsActivity` + a live `SharedPreferences` listener inside the running service |
| Toast on every successful update | `LocationForegroundService.onNewLocation()` |
| Records (timestamp + coordinates) stored in Room | `LocationEntity` / `LocationDao` / `AppDatabase` |
| Java | every class in the project |
| XML UI | `activity_main.xml`, `activity_settings.xml`, `item_location.xml` |
| Room Database | see above |
| Foreground Service | `LocationForegroundService`, `foregroundServiceType="location"` |

## What it looks like

Dark theme, pill-shaped buttons, and a card-style list — not the default
Material blue/white look. See `res/values/colors.xml` and the `bg_*.xml`
drawables for the full palette and shapes.

## Project structure

```
app/src/main/java/com/sudiptaroy/locationtracker/
├── MainActivity.java                 # permission flow, start/stop service, RecyclerView list
├── SettingsActivity.java             # change fetch interval
├── LocationForegroundService.java    # the actual background tracking logic
├── adapter/
│   └── LocationAdapter.java          # ListAdapter + DiffUtil for the location list
├── db/
│   ├── LocationEntity.java           # one stored record (id, lat, lng, timestamp)
│   ├── LocationDao.java              # insert / query / retention-cleanup
│   └── AppDatabase.java              # Room singleton + dedicated write executor
└── util/
    └── PrefsHelper.java              # single source of truth for the fetch interval

app/src/main/res/
├── layout/      activity_main.xml, activity_settings.xml, item_location.xml
├── values/      colors.xml, strings.xml, themes.xml
└── drawable/    ic_app_icon.xml, ic_notification.xml, bg_*.xml, dot_*.xml
```

## Architecture

Three layers, each only aware of the one below it:

```
Presentation   MainActivity, SettingsActivity        (what the user sees/taps)
Service        LocationForegroundService             (the engine; independent of any UI)
Data           Room (Entity/DAO/Database) + Prefs     (storage; knows nothing about UI)
```

The Service never depends on an Activity being open — that decoupling is what
lets tracking survive the app being minimized or swiped from recents.

## Running it

1. Open the project root in Android Studio (Iguana or newer).
2. Let it sync. If Android Studio asks to generate a Gradle wrapper (the
   wrapper jar isn't checked into this repo, only `gradle-wrapper.properties`
   pinning the version), accept it — or run
   `gradle wrapper --gradle-version 8.7` once if you have Gradle installed locally.
3. Run on a **physical device** — background location behaves differently
   (and often more aggressively) on emulators, and the interview requires a
   physical device anyway.
4. On first launch, tap **Start**. You'll be asked for, in order:
   - Fine + coarse location
   - Background location (Android 10+, a separate dialog by OS design)
   - Notification permission (Android 13+)
   - A battery-optimization exemption prompt
   - On Xiaomi/Oppo/Vivo/Realme/OnePlus devices, a one-time in-app hint about
     enabling Autostart manually (no public API covers this)
5. Tap **Settings** to change the interval (1–180 minutes) at any time — takes
   effect immediately on the already-running service, no restart needed.
6. Tap **Stop** to stop tracking.

## Verifying it's actually working

| Check | Confirms |
|---|---|
| Notification appears right after Start | Foreground service is alive |
| Toast on each fetch | The cycle is running |
| Notification text updates each time | The cycle is *repeating*, not one-shot |
| List grows on its own, no refresh | `LiveData` → Room → UI wiring works |
| Survives Home + swipe from recents | Service truly decoupled from the Activity |
| Settings change takes effect on next fetch | The live preference listener works |
| Database Inspector (Android Studio → App Inspection) shows new rows live | Confirms Room writes directly, independent of the Toast/UI |

## Testing without waiting for real intervals

- Set the interval to `1` minute in Settings.
- Emulator: Extended Controls → Location tab, or `adb emu geo fix <lon> <lat>`.
- Physical device: walking around naturally produces different coordinates
  each fetch.

## Hardening pass (bugs found and fixed, not just documented)

- Foreground service callback wrapped in `try/catch (Throwable)` — a single
  bad location fix can no longer crash the whole service.
- Checks Google Play Services availability on start; fails with a clear Toast
  instead of silently doing nothing.
- Detects the device's location toggle being switched off/on mid-session
  (`PROVIDERS_CHANGED`) and reflects that in the notification + a Toast.
- Discards stale/cached fixes older than ~2x the configured interval.
- Debounces near-duplicate fixes (e.g. the immediate fix that can land right
  after a settings-driven restart of location updates).
- Automatic Room retention cleanup (30 days), run every 20th insert, instead
  of the table growing unbounded.
- Removed an unused `LocationDao.getCount()` that would have thrown if ever
  called from the main thread.
- Notification uses a proper flat monochrome icon instead of a borrowed
  system icon that rendered inconsistently across OEM skins.
- `RecyclerView` list uses `ListAdapter` + `DiffUtil` instead of
  `notifyDataSetChanged()` on every fetch.
- Settings enforces a 1–180 minute range and warns (without blocking) under
  2 minutes.
- Requests exemption from standard Android battery optimization (Doze) after
  permissions are granted.
- One-time in-app hint for known aggressive OEMs about manually enabling
  Autostart.

### What's intentionally *not* fixed in code (inherent OS/OEM behavior)

- A permission revoked mid-session, after the service has already subscribed
  to updates, has no callback Android fires — it just silently stops
  delivering fixes.
- MIUI/ColorOS/One UI background process killing beyond what the standard
  battery-optimization exemption covers — no public API exists for this.
- The brief coverage gap immediately after a process death + `START_STICKY`
  restart, while GPS re-acquires a fix from cold.

## Design choices, by intent

This was built to clearly demonstrate the four required pieces (foreground
service, configurable interval, Toast feedback, Room storage) without extra
architectural layers — no MVVM, no Hilt, no Repository abstraction. Happy to
discuss extending it (a Repository layer, WorkManager as a battery-friendlier
fallback, unit tests for the DAO, etc.) in the interview.

## APK

Not included in this repo. Generate it locally in Android Studio:
**Build → Build Bundle(s) / APK(s) → Build APK(s)** — output lands in
`app/build/outputs/apk/debug/`.
```

This is now also committed into the actual project repo on disk (11 commits total), so it's already in sync if you want the zip again later.

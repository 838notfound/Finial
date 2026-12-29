# Finial

Native Android companion client for **Plinth** desk clock devices (`com.finial.clock`).

Finial connects to a Plinth clock over the local Wi-Fi network using the HTTP/1.1 LAN REST and mDNS protocol defined in [PLINTH_CLIENT_GUIDELINES.md](PLINTH_CLIENT_GUIDELINES.md). All alarm scheduling, audio, and ringing run on the Plinth hardware itself while Finial manages alarms, device pairing, and media playback control from Android.

## Features

- **LAN Discovery & Manual Pairing**: Discovers `_plinth-alarm._tcp.` services via Android `NsdManager`, caches the active endpoint locally in Room, supports optional `X-Plinth-Pin` authentication, and allows manual `host:port` entry when multicast mDNS is blocked.
- **Plinth Alarm Management**: Creates, edits, enables/disables, and deletes alarms stored on the paired Plinth clock, with live synchronized clock/countdown readouts (`deviceTimeMillis` anchored to monotonic `elapsedRealtime`), per-alarm skip/delay date overrides (`skippedDates` calendar picker and `skippedSummary` badges), per-alarm ringtone selection, and quick access to Plinth's Web UI.
- **Alarm Sounds & Audio Uploads**: Dedicated Alarm Sounds screen listing Plinth defaults, custom uploaded sounds, internal storage audio files, and system alarm tones (`GET /api/v1/sounds`), with top-pinned audio file upload (`POST /api/v1/sounds`, up to 15 MB) and upload deletion (`DELETE /api/v1/sounds`).
- **Countdown Timers & Pomodoro**: Dedicated Timers tab supporting standard countdowns (`POST /api/v1/timer/standard/start`), auto-divided and editable Pomodoro session trees (`plan`, `start`, `tree`), live monotonic countdown display with pause/resume/skip/cancel confirmation, completion ringing state (`isRinging`) with one-tap `Dismiss` (`POST /api/v1/timer/reset`), remote Plinth display page switching (`POST /api/v1/ui/page`) from the main Alarms tab, timer/Pomodoro volume and behavior settings (`/api/v1/timer/settings`), and unified `plinth-timer-sessions.json` (`schemaVersion: 2`) log export/clear (`/api/v1/timer/sessions*`).
- **Config Backup & Restore (`.plconf`)**: Export and import portable `.plconf` JSON backups (up to 4 MB) of Plinth settings, alarms (`replace` or `merge`), and Google Calendar OAuth sessions (`/api/v1/config`).
- **Plinth Device Settings**: Remote configuration of Plinth clock display (`use24Hour`, `showSeconds`, `accentColor`, `clockFont` including Google Sans Flex and Montserrat, variable font axis controls via `fontAxes` / `supportedFontAxes`, `applyFontToDate`, `burnInShift`, `autoBrightness`, `deskBrightness`, `mediaPrioritizePage`, `roundedCorners`, `cornerRadiusDp`), ambient night mode schedule (`startMinutes`/`endMinutes`, weekday mask, wake duration/brightness, non-root behavior), light-level auto-blackout (`lightBlackout` thresholds, hold delay, live `/api/v1/ambient/light` sensor meter, and one-tap calibration), alarm defaults (`defaultSnoozeMinutes`, `autoDismissMinutes`, `defaultVolumeRamp`), LAN web server port/PIN, root sysfs backlight probe/test (`/api/v1/settings/root/*`), and storage status.
- **Google Calendar Sync & Remote OAuth**: Import OAuth `credentials.json` or Client ID/Secret (`POST /api/v1/calendar/oauth`), run loopback PKCE Google sign-in from Android (`auth/start`, `auth/complete`, `auth/disconnect`), toggle per-calendar visibility (`PUT /api/v1/calendar/visible`), trigger immediate syncs, and adjust lookahead/interval rules plus idle auto-return timeout (`idleTimeoutEnabled`, `idleTimeoutSeconds`).
- **Media Control & Phone Bridge**: Displays active Plinth playback metadata and artwork (`<= 384 KB` JPEG), supports interactive seek and transport commands (`play`, `pause`, `previous`, `next`, `seek`, clear), mirrors active phone `MediaSession` state to Plinth, and listens for Plinth remote commands via blocking long-poll (`GET /api/v1/media/commands`).
- **Auto-Connect & Background Reliability**: Reconnects on device boot (`BOOT_COMPLETED`), package updates (`MY_PACKAGE_REPLACED`), Notification Listener binding, and Wi-Fi `NetworkCallback` events, with guided shortcuts for Notification Access, Unrestricted Battery, and OEM Autostart settings.
- **Material 3 Expressive UI**: Built in Jetpack Compose with `MaterialExpressiveTheme` (`MotionScheme.expressive()`), dynamic Material You colors on Android 12+ (`expressiveLightColorScheme()` / dark tonal fallbacks), native `ShortNavigationBar` and adaptive `NavigationRail`, Fade-Through top-level transitions, Horizontal Shared Axis detail transitions, `ButtonGroup`, `SplitButtonLayout`, `LinearWavyProgressIndicator`, `LoadingIndicator`, and edge-to-edge system bar handling.

## Tech Stack & SDK Targets

- **Version**: `v2.0.1` (`versionCode = 13`)
- **Android SDK**: `minSdk = 28` (Android 9), `targetSdk = 36` (Android 16), `compileSdk = 37`
- **Build Toolchain**: Gradle `9.3.1` (Kotlin DSL), Android Gradle Plugin `9.1.0`, Kotlin `2.2.10`, KSP `2.3.6`, Java 17 bytecode target
- **Libraries**:
  - Jetpack Compose BOM `2026.09.00` (`ui`, `foundation`, `animation`)
  - Compose Material 3 `1.5.0` and `material3-window-size-class`
  - Navigation Compose `2.9.6`
  - Room `2.8.5` and DataStore Preferences `1.2.0`
  - OkHttp `4.12.0` and `kotlinx-serialization-json` `1.9.0`
  - Kotlinx Coroutines `1.10.2`

See [gradle/libs.versions.toml](gradle/libs.versions.toml) for the full dependency catalog.

## Project Structure

```text
app/src/main/java/com/finial/clock/
├── FinialApplication.kt         # App initialization and media bridge startup
├── MainActivity.kt              # Edge-to-edge host activity and window size class
├── di/
│   └── FinialContainer.kt       # Manual dependency container
├── domain/
│   ├── AlarmModels.kt           # Plinth status, alarms, media state, and settings models
│   ├── DaysMask.kt              # Weekday bitmask helpers
│   └── NextAlarmCalculator.kt   # Trigger time and countdown formatting
├── data/
│   ├── local/                   # Room database, DAO, and cached entities
│   ├── plinth/                  # OkHttp REST client, kotlinx.serialization DTOs, NSD discovery
│   ├── prefs/                   # DataStore user preferences
│   └── repository/              # Single-source Plinth sync and caching repository
├── media/
│   ├── ArtworkEncoder.kt        # Artwork downscaling, JPEG encoding, and SHA-256 keying
│   ├── BackgroundPermissionHelper.kt # Notification Access, battery, and OEM autostart intents
│   ├── BootAutoConnectReceiver.kt    # BOOT_COMPLETED and MY_PACKAGE_REPLACED receiver
│   ├── MediaBridgeController.kt      # MediaSession bridge, Wi-Fi callback, and command loop
│   └── PlinthMediaListenerService.kt # NotificationListenerService binding hook
└── ui/
    ├── FinialApp.kt             # Adaptive ShortNavigationBar / NavigationRail + NavHost
    ├── components/              # Alarm editor sheet, connection dialogs, weekday & permission UI
    ├── screens/                 # Alarms, Sounds, Media, Devices, Settings, Plinth Settings & Calendar
    └── theme/                   # Material 3 Expressive color, shape, type, and theme wrapper
```

## Building with Gradle CLI

### Prerequisites

1. JDK 17 (or compatible with AGP `9.1.0`).
2. Android SDK Command-Line Tools with `platforms;android-37` (`android-37.0`) and `build-tools;36.0.0`.
3. `local.properties` in the repository root pointing to your Android SDK:
   ```properties
   sdk.dir=/path/to/Android/Sdk
   ```

### Tests, Lint & Debug APK

```bash
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

- Debug APK output: `app/build/outputs/apk/debug/app-debug.apk`
- Lint HTML report: `app/build/reports/lint-results-debug.html`

### Release APK (R8 Minified)

To produce a signed release APK, either create a gitignored `keystore.properties` file in the repository root:

```properties
storeFile=/path/to/your-keystore.jks
storePassword=YOUR_STORE_PASSWORD
keyAlias=YOUR_KEY_ALIAS
keyPassword=YOUR_KEY_PASSWORD
```

or export the equivalent environment variables (`FINIAL_KEYSTORE_PATH`, `FINIAL_STORE_PASSWORD`, `FINIAL_KEY_ALIAS`, `FINIAL_KEY_PASSWORD`), then run:

```bash
./gradlew :app:assembleRelease
```

If signing credentials are omitted, `:app:assembleRelease` generates `app/build/outputs/apk/release/app-release-unsigned.apk`, which can be signed directly with Android SDK `apksigner`:

```bash
$ANDROID_HOME/build-tools/36.0.0/apksigner sign \
  --ks /path/to/your-keystore.jks \
  --ks-key-alias YOUR_KEY_ALIAS \
  --out app/build/outputs/apk/release/Finial-v2.0.1-release.apk \
  app/build/outputs/apk/release/app-release-unsigned.apk
```

## Protocol Specification

See [PLINTH_CLIENT_GUIDELINES.md](PLINTH_CLIENT_GUIDELINES.md) for the complete LAN API contract (`/api/v1/status`, `/api/v1/alarms`, `/api/v1/media`, `/api/v1/media/commands`, `/api/v1/settings`, `/api/v1/config`, `/api/v1/timer*`, `/api/v1/ui/page`, `/api/v1/ambient/light`, `/api/v1/sounds`, `/api/v1/calendar/*`, authentication headers, and elapsed-time sync rules).

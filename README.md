# Volume Float

Lightweight native Android app that provides a floating media-volume control panel. Useful when the physical volume buttons are broken or inconvenient.

## Features

- Floating +/- panel that stays above other apps
- Controls **media volume only** (`STREAM_MUSIC`)
- Drag the panel and it snaps to the nearest screen edge (left / right / top / bottom)
- Last position is remembered (edge + normalized offset)
- Auto-fades to 30 % opacity after 3 seconds of inactivity; returns to full opacity on touchhxbh
- Minimal foreground service with a low-importance, silent notificatiook lahn
- No internet, no analytics, no ads, no unnecessary permissions

## Requirements

- **Minimum Android**: 10 (API 29)
- **Target / Compile SDK**: 35
- Kotlin, Android Views, WindowManager, Canvas custom view

## Permissions

| Permission | Reason |
|---|---|
| `SYSTEM_ALERT_WINDOW` | Draw the floating panel over other apps |
| `FOREGROUND_SERVICE` | Keep the overlay service alive |
| `FOREGROUND_SERVICE_SPECIAL_USE` | Required type for a persistent floating UI that is not media playback, camera, etc. |
| `POST_NOTIFICATIONS` (Android 13+) | Show the ongoing service notification |

No `INTERNET` permission is requested.

## How to use

1. Install the APK (debug build is sufficient for testing).
2. Open **Volume Float**.
3. Grant **Display over other apps** (the app shows a short explanation and a button that opens the system settings page).
4. On Android 13+ you may also be asked for notification permission (recommended so the service stays reliable).
5. Tap **Activate**. The floating panel appears.
6. Tap **+** / **−** to change media volume. Drag the panel to move it; release to snap to an edge.
7. Stop from the app button or from the notification action.

## Build locally

```bash
# JDK 17 required
./gradlew clean testDebugUnitTest assembleDebug
```

Debug APK location:

```
app/build/outputs/apk/debug/app-debug.apk
```

## GitHub Actions

On every push / PR / manual dispatch the workflow:

1. Sets up JDK 17 and Android SDK
2. Runs `./gradlew clean testDebugUnitTest assembleDebug`
3. Uploads `app-debug.apk` as an artifact named `app-debug`

Download the artifact from the Actions run page, then install on a device:

```bash
adb install -r app-debug.apk
```

## Unit tests

`SnapCalculator` (edge detection and position restore) is covered by pure JVM unit tests that do not require a device or emulator.

## Known limitations

- The floating panel requires the special “Display over other apps” permission; it cannot be granted automatically.
- On some OEM skins the overlay or foreground-service behaviour may differ slightly.
- The first version does **not** auto-start on boot.
- Only media volume is controlled; ringer / notification / alarm streams are never touched.
- Debug APK is unsigned for release; for production you must configure your own signing key.

## Project structure (main files)

```
app/src/main/java/com/volumefloat/
  MainActivity.kt          # Simple control screen
  FloatingService.kt       # Foreground service + WindowManager
  FloatingView.kt          # Custom Canvas +/- panel, touch handling
  AudioController.kt       # STREAM_MUSIC volume adjustments
  PositionManager.kt       # SharedPreferences persistence
  SnapCalculator.kt        # Pure snap / restore logic
```

## License

This project is provided as-is for educational and personal use.
gg
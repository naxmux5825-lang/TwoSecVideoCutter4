# Smart Vision Auto Clicker

Android app prototype with conservative accessibility-label matching.

## Implemented
- Save one exact UI label locally.
- Choose All Apps Mode or select an installed launcher app for Single App Mode.
- Start, Pause, Resume, and Stop controls.
- Only exact text/content-description matches are considered.
- If two or more matching labels are visible, the service refuses to click.
- A 1.2-second click throttle and 500-node scan cap limit repeated actions.

## Still not implemented
- C: user-taught screen coordinate/region selection and tracking.
- B: screenshot/pixel/image template recognition, including targets that move.
- Visual confidence scoring, automatic template capture, and device-level testing.

## Platform limits and safe use
The user must explicitly enable the Accessibility service. Some apps do not expose controls to Accessibility; secure windows may hide content; Android may stop background services. A unique exact label can still identify the wrong control on a different screen, so test only in a safe app and stop automation before sensitive actions. No app can guarantee zero false positives or uninterrupted operation forever.

## Build
Use JDK 17 and Android Gradle Plugin 8.7.3. From this directory run:

```bash
gradle :app:assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

# Smart Vision Auto Clicker

Android project with a conservative first-stage accessibility-label click matcher.

## Current first-stage features
- Save one exact UI label as the target.
- All Apps Mode or Single App Mode (package name required for the latter).
- Start, Pause, Resume, and Stop controls.
- Target settings persist locally on the device.
- Clicks are attempted only when an accessibility node's text or content description exactly matches the saved label and a clickable enabled ancestor exists.
- A 1.2-second click throttle and a 500-node scan cap reduce repeated actions.

## Not implemented yet
- Pixel/image template recognition.
- User-taught visual region or point tracking when a target moves.
- Automatic app picker and screenshot-based visual matching.

## Safety and platform limits
Android requires the user to explicitly enable the Accessibility service. Some apps do not expose their controls to Accessibility, and secure windows may hide content. Android may stop background services. Exact label matching can still click an unintended control if different screens use the same label; test carefully and stop automation before sensitive actions. No app can guarantee zero false positives or uninterrupted operation forever.

## Build
Use JDK 17 and Android Gradle Plugin 8.7.3. From this directory run:

```bash
gradle :app:assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

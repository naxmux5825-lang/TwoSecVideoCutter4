# Smart Vision Auto Clicker

Android starter project for a user-taught visual click assistant.

## Planned modes
- Single App: limit automation to a selected package.
- All Apps: operate across apps where Android permits Accessibility and screen-capture access.
- Point learning: record a user-selected target location/region.
- Image learning: save a visual template and look for it on screen.
- Persistent targets, confidence threshold, and Start/Pause/Stop controls.

## Safety and platform limits
This is a starter implementation, not a finished APK. Android requires explicit user approval for Accessibility and screen capture. Screen capture can be interrupted by Android, app changes, secure windows, battery management, or device restarts. No app can guarantee zero false positives or uninterrupted operation forever. The implementation must fail closed: do not click when the target is ambiguous or the screen cannot be verified.

## Build
Open this folder in Android Studio (or import the project root) with Android Gradle Plugin 8.7.3 and JDK 17. Build the debug APK using:

```bash
gradle :app:assembleDebug
```

The current starter includes the app shell and Accessibility service declaration. Visual template capture/matching and the teaching overlay are next implementation steps; they are not yet complete.

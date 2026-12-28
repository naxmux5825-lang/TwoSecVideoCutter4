# Smart Vision Auto Clicker

Android accessibility-based automation prototype.

## Implemented
- Save one exact UI label locally and click only a unique exact text/content-description match.
- Choose All Apps Mode or select an installed launcher app for text matching in Single App Mode.
- Start, Pause, Resume, and Stop controls.
- Teach a visual target: open the target app, tap the middle of the target, and the service captures a small screenshot template.
- On Android 11/API 30+, periodically capture the screen and search for the taught visual patch. If the target moves within the same screen, the patch can be found at its new position.
- Visual matching is bound to the app package where the target was taught. It uses a conservative similarity threshold, rejects ambiguous matches, and throttles clicks.
- If a visual template exists, visual matching takes priority over text matching.

## Limitations
- Visual matching is basic pixel-template matching, not a trained AI vision model. It may miss targets after animation, scaling, theme/color changes, overlays, scrolling, or substantial appearance changes.
- A similar-looking patch elsewhere can still be a false positive; the confidence and ambiguity checks reduce but cannot eliminate this risk.
- Secure windows and apps that block screenshots cannot be recognized. Screenshot capture is supported on Android 11/API 30 and newer.
- The template is a small patch around the tapped point, so tap the centre of a stable, distinctive target. Re-teach after layout or appearance changes.
- All Apps / Single App selection applies to text matching; visual matching always stays in the app package used during teaching for safety.
- Accessibility service must be enabled by the user. Android may stop background work; uninterrupted operation is not guaranteed.
- Test only on non-sensitive screens. Do not use it for payments, purchases, account changes, messaging, or other consequential actions.

## Build
Use JDK 17 and Android Gradle Plugin 8.7.3. From this directory run:

```bash
gradle :app:assembleDebug
```

The debug APK is produced at `app/build/outputs/apk/debug/app-debug.apk`.

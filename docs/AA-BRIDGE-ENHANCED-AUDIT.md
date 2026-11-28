# AA Bridge Enhanced — Initial Technical Audit

## Scope

Audit of the source archive supplied by the project owner. This is a static source review; no application code has been changed in this audit.

## Existing architecture

- Android application module: `app`.
- Protocol library module: `protocol`.
- Kotlin + Android SDK 34, Kotlin 1.9.24, AGP 8.5.2, Gradle 8.9, Java 17.
- Minimum Android version: API 29 (Android 10); target SDK: API 34.
- Main car-screen UI: `app/src/main/kotlin/dev/caraalink/video/CarHomePresentation.kt`.
- Car display lifecycle: `app/src/main/kotlin/dev/caraalink/video/CarDisplay.kt` and `app/src/main/kotlin/dev/caraalink/link/CarSession.kt`.
- Existing home data: `app/src/main/kotlin/dev/caraalink/home/`.
- Existing settings: `app/src/main/kotlin/dev/caraalink/settings/`.
- USB, Wi-Fi and Android Auto transport/session code are separated into their own packages.

## Findings relevant to the requested evolution

### Dashboard and visual design

`CarHomePresentation` is a native Android `Presentation` shown on the car display. It builds the dashboard using Android Views, not Jetpack Compose. Existing pages are Home, Prayer, Radio, YouTube and Appearance. The current dark/glass visual language, gradient background, accent color and font color controls can be retained.

The current appearance settings only customize colors and gradient. There is no general widget-placement or dashboard-layout editor yet. Most layout dimensions and page contents are constructed directly in `CarHomePresentation`.

### Application launcher

`home/AppLauncher.kt` currently provides only `findByLabel(context, needle)`, which searches launcher activities by display label. The car dashboard uses it for a hard-coded Yacine TV shortcut. There is no full application catalogue, favorites model, custom app grid or per-profile launcher configuration.

The manifest declares launcher-intent package visibility through `<queries>`, which is the appropriate starting point for listing launchable apps on Android 11+. We should continue to request only the package visibility actually needed rather than adding broad package access by default.

### WhatsApp notifications and replies

The source contains no `NotificationListenerService`, notification-listener settings flow, or notification `RemoteInput` reply implementation. The manifest's `POST_NOTIFICATIONS` permission alone does not grant access to read other apps' notifications. Notification mirroring would require an explicitly enabled Android Notification Access service. Reply support must be limited to notification actions that expose a compatible reply `PendingIntent`/`RemoteInput`; it cannot be guaranteed for every WhatsApp notification or Android version.

Launching WhatsApp is a separate, lower-risk feature and can be implemented through its installed launcher activity. The dashboard should not attempt to reproduce WhatsApp's full private interface.

### Settings and persistence

Appearance and home data currently use the `car_home` SharedPreferences file, while general app settings use AndroidX `PreferenceManager` defaults. A dashboard editor should introduce a typed, versioned layout model and persistence layer rather than scattering new preference keys throughout the presentation class.

### Security and maintenance

- The app manifest globally enables `usesCleartextTraffic="true"`. Audit HTTP endpoints and WebView use, then narrow cleartext access or remove it if no legitimate endpoint requires it.
- The AA head-unit certificate and matching private key are included in assets. The accompanying provenance file says they are a publicly distributed interoperability credential, but also notes that it represents a JVC Kenwood identity and that redistribution is the exposure to assess. This is not the Android APK signing key. Keep this under explicit review before release.
- `app/debug.keystore` is committed intentionally for reproducible debug builds. It must remain debug-only and must never be used to sign production releases.
- There are Kotlin files at the repository root that duplicate files under `app/src/main/kotlin`. Gradle compiles the app source-set copies; the root-level copies are not the active app source set. Avoid editing the root duplicates.
- `protocol/src/main/kotlin/.../CarbitLinkProtocol.kt` is intentionally an empty isolation boundary. Do not invent or fill protocol behavior without evidence and regression tests.
- CI currently runs on pushes to `main` and on pull requests. A push directly to `enhanced-v2` will not trigger the push workflow unless the branch is added or a PR is opened.

## Recommended implementation order

1. Preserve the existing dashboard and establish screenshot/build baselines.
2. Add a general app catalogue and favorites, starting with launch-only WhatsApp integration.
3. Add a versioned dashboard layout model and an edit mode for choosing/reordering visible cards and shortcuts.
4. Add an opt-in notification access service and display safe notification summaries.
5. Add contextual voice reply only for notifications that expose supported reply actions; require explicit user consent and keep controls driver-safe.
6. Improve diagnostics and reconnection only after baseline regression tests are in place.
7. Revisit SDK/dependency upgrades and manifest network policy as separate, testable changes.

## Validation status

The Gradle build and unit tests could not be executed in this environment because the Gradle 8.9 distribution could not be downloaded (`UnknownHostException: services.gradle.org`). No build or test result is claimed. Re-run `./gradlew assembleDebug testDebugUnitTest --no-daemon` in an environment with the Android SDK and network access.

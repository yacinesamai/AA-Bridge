<p align="center">
  <img src="docs/logo.svg" alt="AA Bridge" width="480" />
</p>

AA-Bridge brings Android Auto projection to compatible car screens that expose CarbitLink, EasyConnection, QDLink, or a standard Android Open Accessory (AOA) interface.

The Android app runs on the phone and manages the connection to the car. It includes the existing CarbitLink/QDLink connection path and an **embedded AAP engine based on the AARE protocol library**. The AAP engine is part of AA-Bridge: it does not require installing or manually opening the separate AARE application.

## Connection support and current status

| Connection path | Current implementation | Important note |
|---|---|---|
| CarbitLink / EasyConnection USB | Existing AA-Bridge transport | Uses the Android Auto head-unit-server path already supported by the project. |
| QDLink USB | Existing AA-Bridge transport | Wireless QDLink is not supported by this path. |
| Standard Android Auto AOA USB | Embedded AAP transport | Auto-launch filters recognise the standard accessory model names. First-time head-unit certificate approval remains explicit. |
| Wireless | Existing Wi-Fi Direct connection path | The embedded AAP wireless Bluetooth/WPP bootstrap is not yet integrated. Do not assume the new embedded USB path also enables AAP wireless. |

The standard AOA USB integration is still subject to testing with the actual head unit. A successful CI build proves that the project compiles and its automated unit tests pass; it does not prove compatibility with every car or USB accessory identity.

## Screenshots

<p align="center">
  <img src="docs/screenshots/home-searching.png" alt="AA Bridge looking for the car" height="440" />
  <img src="docs/screenshots/nearby-cars.jpg" alt="Choosing the car from the Nearby cars list" height="440" />
  <img src="docs/screenshots/home-connected.jpg" alt="AA Bridge connected" height="440" />
</p>
<p align="center">
  <img src="docs/screenshots/car-screen.jpg" alt="Android Auto projected on the car screen" width="640" />
</p>

## Requirements

- Android phone running Android 10 or newer.
- A compatible car screen and a USB data cable for wired projection.
- For wireless connection, Wi-Fi and the car's supported wireless phone-link mode.
- Android Auto installed for the legacy CarbitLink/QDLink connection path.

## Download the latest build

There is not yet a signed production release published in this repository. The CI workflow builds a **debug APK signed with the project's shared debug key** and stores it as a GitHub Actions artifact for 14 days.

1. Open the [AA-Bridge Actions runs](https://github.com/yacinesamai/AA-Bridge/actions/workflows/android-ci.yml).
2. Open the latest successful run on the `main` branch.
3. In **Artifacts**, download the `AA-Bridge-debug-...` ZIP.
4. Extract it and install `app-debug.apk` on the phone.

Because debug builds use the same repository key, a newer CI APK can normally update an earlier CI build without uninstalling it. A production release signed with a private release keystore is a separate step; never publish the private keystore or its passwords in the repository.

## First setup

1. Install the APK and open AA-Bridge once.
2. Grant the permissions requested for the features you use (notifications, nearby devices/location, microphone, and phone functions).
3. For CarbitLink/EasyConnection or QDLink, follow the in-app setup and the Android Auto head-unit-server instructions shown by the app.
4. For a standard AOA accessory, connect the USB cable and choose AA-Bridge in Android's accessory chooser if prompted. If the head unit presents a new certificate, review and explicitly approve its fingerprint through the app's notification before reconnecting.
5. For wireless, keep the car's phone-link screen open and use **Connect without a cable** in AA-Bridge.

## Phone certificate handling

For embedded AAP, AA-Bridge checks for a Google Automotive Link-issued phone certificate. On first launch it attempts to retrieve the current certificate and PKCS#8 key from the public [iscle/android-auto-certificates](https://github.com/iscle/android-auto-certificates) repository. Before storing or using them, the app verifies the certificate against a pinned SHA-256 fingerprint of the Google Automotive Link CA, checks the certificate signature and verifies that the private key matches the leaf certificate. The files are kept in the app's private internal storage.

This is a network request to a third-party source; it is not an upload of phone data. If the source is unavailable, AA-Bridge keeps a local self-signed fallback, which only works with head units that accept it. The head unit's own certificate is still checked separately and must be explicitly approved when it is not already trusted.

## Every drive

- **USB:** connect the phone to the car. Android should route a recognised accessory attach to AA-Bridge; the foreground service then starts the matching connection path.
- **Wireless:** open AA-Bridge and select the remembered or discovered car. The current wireless path is separate from the embedded AAP USB transport.
- Keep the phone paired to the car over Bluetooth if calls and media audio are routed through the car's Bluetooth system.

## Troubleshooting

- **AA-Bridge does not open on USB attach:** check that the car is presenting an accessory identity supported by `app/src/main/res/xml/accessory_filter.xml`, and check Android's default USB accessory app selection.
- **AAP asks for certificate approval:** verify the displayed fingerprint belongs to the car you are connecting to, then approve it explicitly. Do not disable certificate verification.
- **CarbitLink/QDLink asks for the Android Auto server:** follow the in-app instructions to start the legacy Android Auto head-unit server.
- **Wireless car not found:** keep the car on its phone-link screen, enable Wi-Fi and nearby-device permissions, and retry discovery.
- **Connection drops:** use the in-app diagnostics/log-sharing action so the transport and reconnect logs can be reviewed.

## Build and tests

Requires JDK 17 and the Android SDK (platform 34 and build-tools 34.0.0).

```bash
git clone --recurse-submodules https://github.com/yacinesamai/AA-Bridge.git
cd AA-Bridge
./gradlew assembleDebug testDebugUnitTest
```

The AARE phone-side protocol engine is included as the pinned `third_party/AARE` Git submodule and built as a library; the AARE APK and its separate UI are not bundled.

Release builds are signed only when a local, gitignored `keystore.properties` file supplies `storeFile`, `storePassword`, `keyAlias`, and `keyPassword`.

## Credits and licence

Based on [CarAALink](https://github.com/JObersi10/CarAALink) by JObersi10. The embedded AAP engine is based on [AARE](https://github.com/prototux/AARE). The Android Auto head-unit certificate asset and its provenance are documented in [PROVENANCE.md](app/src/main/assets/aa/PROVENANCE.md).

GPL-3.0, see [LICENSE](LICENSE).

Android Auto is a trademark of Google LLC. AA-Bridge is not affiliated with Google or the makers of CarbitLink or QDLink.

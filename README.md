# CHRONO TOR

A native Android browser project designed to route supported browsing through an embedded Tor client.

## Status

**Early development — not ready for browsing or distribution.** The current repository contains the Android application scaffold and the Guardian Project Tor Android dependency. It does not yet start Tor, route browser traffic, or provide a functional browser. The app deliberately makes no simulated connection claim.

## Architecture direction

- Kotlin + Jetpack Compose for native Android UI.
- Guardian Project `tor-android` for the locally managed Tor daemon.
- A dedicated browser networking adapter with strict fail-closed routing.
- Onion destinations must never fall back to clearnet.
- No remote browsing gateway and no analytics by default.

The browser engine/proxy integration is an explicit engineering gate. Android WebView does not natively provide a SOCKS5 browser setting; a tested local HTTP CONNECT-to-SOCKS bridge or an engine with a verified proxy configuration is required before enabling navigation.

## Build

1. Install Android Studio with JDK 17 and Android SDK 35.
2. Open this repository in Android Studio.
3. Allow Gradle to sync.
4. Build with **Build > Build Bundle(s) / APK(s) > Build APK(s)**.

Or run:

```bash
./gradlew assembleDebug
```

The debug APK is written to `app/build/outputs/apk/debug/app-debug.apk`.

## Tor dependency

The project uses Guardian Project's maintained `info.guardianproject:tor-android:0.4.9.18` artifact from its Maven repository. Check upstream release notes before updating it.

## Security

No anonymity guarantee is made. Security claims will only be added after implementation and reproducible testing. Do not use this development build for sensitive browsing.

## Planned milestones

1. Tor lifecycle and bootstrap state reporting.
2. Local SOCKS endpoint and authenticated control channel.
3. Browser engine integration and fail-closed proxy enforcement.
4. Onion/HTTPS navigation, tabs, bookmarks and downloads.
5. Privacy controls, bridge configuration and data clearing.
6. Automated networking/security tests and signed release pipeline.

## License

To be selected after dependency/license review. Third-party components retain their own licenses.

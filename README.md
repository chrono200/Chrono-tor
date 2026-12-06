# CHRONO TOR

Native Android Tor browser project by Chronodisrup.

## First implementation milestone

- Embeds Guardian Project's native Tor Android service.
- Waits for the service's real `ON` status before unlocking navigation.
- Reads the SOCKS port exposed by the embedded service.
- Intercepts WebView HTTP(S) GET requests and opens them through a loopback SOCKS proxy using unresolved hostnames (Tor-side DNS).
- Locks requests until Tor is ready and blocks failed proxy requests.
- Disables JavaScript, DOM storage, file access, and content access by default.

## Known limitations — test build, not a hardened anonymity browser

Android WebView's interception API does not expose request bodies, so this version blocks non-GET requests (including form submissions). Complex sites may not work. This version has not yet passed physical-device leak testing and does not provide comprehensive browser isolation, per-tab circuits, anti-fingerprinting defenses, downloads, bookmarks, or a full proxy-bypass test suite. A page rendering is not proof that every WebView network path is covered. Do not use this build for high-risk activity.

The next engineering milestone should replace the limited WebView interception design with a browser engine that supports an enforceable SOCKS proxy configuration, then test proxy bypasses and Tor disconnect behavior on physical devices.

## Build

Requires JDK 17, Android SDK 35, and Gradle 8.11:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

## Device test

1. Install the debug APK on Android.
2. Open CHRONO TOR and wait for the embedded Tor service to report connected.
3. Confirm the app loads the Tor Project connection-check page.
4. Try a legitimate onion address published by that service on its official website.
5. If Tor disconnects or a proxy request fails, requests should be blocked.

No onion address is bundled or guessed.

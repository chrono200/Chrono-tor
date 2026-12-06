# CHRONO TOR

Native Android browser by Chronodisrup. The current milestone is a multi-tab browser shell with a process-wide SOCKS proxy override supplied by AndroidX WebKit.

## Current implementation

- Embedded Guardian Project Tor service.
- Waits for Tor's circuit-established status and reads the SOCKS listener port.
- Applies AndroidX WebKit `ProxyController` with a SOCKS rule for `127.0.0.1:<port>`.
- Does not configure a direct-connection fallback rule.
- Uses WebView's native network stack rather than manually fetching intercepted GET requests. This is intended to preserve normal browser request methods, request bodies, redirects and subresources.
- Multi-tab shell, address/search bar, home dashboard, back/forward, bookmarks and in-memory history.
- Browser menu with find-in-page, desktop-site toggle, page source, developer console/network request log, DOM snapshot, and basic settings.
- Custom Chrono launcher artwork and app branding.
- Download initiation is deliberately held until a download manager can be implemented over the same Tor proxy. The Android system DownloadManager is not used because it could bypass the browser proxy.

## Important limitations

This is an experimental build, not a hardened anonymity browser and not independently audited. A successful Tor circuit does not guarantee that every destination is reachable through an exit relay. Some sites block Tor exits, some exits cannot reach a destination, and network operators may interfere with Tor connections. A SOCKS error such as `Host unreachable` is a Tor/network/destination routing failure, not proof that the browser should fall back to clearnet.

The app must remain fail-closed: if Tor is unavailable or the WebView proxy feature is unsupported, browsing remains locked. Do not use this build for high-risk activity. Physical-device testing, proxy-bypass testing, crash/lifecycle testing, and independent security review remain necessary.

## Build

Requires JDK 17, Android SDK 37, and Gradle 9.3.1:

```bash
gradle assembleDebug
```

APK output: `app/build/outputs/apk/debug/app-debug.apk`.

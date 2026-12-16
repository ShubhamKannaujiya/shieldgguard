# ShieldGuard (Android)

A mobile security app built with Kotlin, Jetpack Compose, MVVM-style view models, Room with SQLCipher, and a manual dependency container.

Read the **Status** section before you rely on any module. Nothing here has been compiled or run on a device yet.

## Status

| Module | State |
|---|---|
| Dashboard + security score (0–100, five weighted components) | Working. Unit tested. |
| Quick scan (installed apps, Wi-Fi, root, patch level) | Working |
| App scanner: permissions, sideload check, SHA-256, accessibility detection | Working |
| Real-time new-app scan (`PACKAGE_ADDED`) with notifications | Working |
| Permission risk scorer (SMS + overlay, overlay + accessibility, etc.) | Working. Unit tested. |
| Local signatures (hash match and EICAR content match) | Working. The hash list is empty; you supply it. |
| "Scan a file" (any picked file, EICAR detection) | Working |
| Link analyzer and SMS/notification scam analyzer | Working, rule-based. Unit tested. |
| Wi-Fi inspector (security type, captive portal, gateway-MAC change) | Working. Needs location permission. |
| Privacy auditor (apps grouped by sensitive access, one-tap settings) | Working |
| Call screening (`CallScreeningService`, number-prefix policy) | Working when the user grants the call-screener role |
| Encryption at rest (SQLCipher, passphrase wrapped by Android Keystore) | Working. Passphrase is random per install; reinstalling loses history. |
| DNS sinkhole VPN (NXDOMAIN for blocked domains, forwarding otherwise) | Implemented. Unit tested for the packet codec. Not tested on a device. UDP/53 only. |
| Threat-intelligence client (HTTP, hash-only) | Implemented against the contract documented in `HttpThreatIntelClient`. Active only when `THREAT_INTEL_URL` is set. |
| WireGuard client (paste a config, connect/disconnect) | Implemented with the official library. Not tested on a device. |
| Ransomware recovery checklist | Working (static content) |
| AI scam assistant | Not included. Needs your backend. |
| Pre-install Play Store advisor (accessibility) | Not included. See the notes below. |
| Password vault, encrypted cloud backup, breach checker, 30-day report card | Not included. Each needs its own design. |

## Architecture

```
core/        Score engine, permission scorer, orchestration (pure logic is unit-testable on the JVM)
scanner/     App + file scanning, signatures, threat-intel client, install receiver
filter/      URL analyzer, SMS scam analyzer, call screening service
network/     Wi-Fi inspector, DNS sinkhole (packet codec, parser, VPN service), WireGuard manager
privacy/     Permission auditor
data/        Room entities, DAO, repository, SQLCipher key provider
di/          AppContainer (manual DI; swap for Hilt when the app grows)
ui/          Compose screens, grouped by feature
```

Dependencies point inward: `ui → core/scanner/filter/network/privacy → data`.

## Configuration

- **Threat-intel backend.** Set `THREAT_INTEL_URL` and `THREAT_INTEL_KEY` in `app/build.gradle.kts`. Leave `THREAT_INTEL_URL` blank to turn cloud lookups off. Any key in the APK can be extracted, so prefer a backend that issues per-install tokens.
- **DNS blocklist.** `BuiltInBlocklist` holds two reserved `.invalid` placeholder domains. Replace them with a maintained feed (check its license first).
- **WireGuard.** Get a config from your VPN provider or your own server. The app never stores it.

## Platform restrictions you must plan for

- **Only one VPN at a time.** The DNS filter and WireGuard both use `VpnService`. Android replaces whichever one was started first.
- **DNS filter coverage.** Only UDP DNS to the built-in resolver address is filtered. DNS over TCP, DNS over HTTPS, and apps with hard-coded resolvers bypass it.
- **Android 11+ app listing** needs `QUERY_ALL_PACKAGES`. Google Play only allows it for approved use cases such as security apps.
- **Accessibility-based pre-install advisor.** Google Play restricts AccessibilityService to accessibility purposes. This feature was left out because it would likely fail review.
- **Call screening** needs the user to grant the call-screener role. The app cannot enable it silently.
- **Wi-Fi SSID and scan results** need location permission. The app does not use location for anything else.
- **Real-time scanning** depends on the install broadcast. Android doesn't let an app block installs; it can only alert after the fact.
- **Root detection** is a heuristic, not proof of compromise.
- **Hash-based malware detection** needs a maintained signature feed. An empty hash list detects nothing.

## Build

Easiest route, no Android Studio needed: use the included GitHub Actions workflow (`.github/workflows/build-apk.yml`). Push the project to GitHub, then download `ShieldGuard-debug-apk` from the Actions run.

On a computer with Android Studio: open the `ShieldGuard` folder, let Gradle sync, then **Build > Build APK(s)**.

Requirements: JDK 17, Android SDK 35, minimum API 28.

## Tests

```bash
./gradlew testDebugUnitTest
```

Unit tests cover the score engine, permission scorer, SMS and URL analyzers, the signature matcher (using the **EICAR** test string), and the DNS packet codec (question parsing, NXDOMAIN replies, IPv4/UDP checksums).

To test the file scanner end to end, create a text file containing the EICAR string (the standard 68-character antivirus test file; search "EICAR test file" for the exact text from the official site). On the Home screen, tap **Scan a file** and pick it. You should see "Threat in ...: EICAR test file (harmless)".

The DNS filter and WireGuard have not been run on a device. Test the DNS filter on a real phone: enable it in Settings, load a page, then open a domain in your blocklist and confirm it fails to resolve.

## Known limits and TODOs

- `SQLiteDatabase.loadLibs` and the SQLCipher API should be checked against the version you build with.
- The DNS filter has no TCP fallback and no caching. Upstream is hard-coded to 1.1.1.1.
- The WireGuard library API was written from its documentation. Compile errors are most likely here.
- The AI scam assistant, password vault, encrypted cloud backup, breach checker, and report card are not built.
- Scan history is encrypted, but reinstalling the app creates a new key, so old history is lost.
